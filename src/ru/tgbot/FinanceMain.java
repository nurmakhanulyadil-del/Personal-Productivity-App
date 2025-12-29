package ru.tgbot;
import java.sql.SQLException;
import java.util.*;

abstract class Transaction {
    protected final double amount;
    protected final String category;
    public Transaction(double amount, String category) {
        this.amount = amount;
        this.category = category;
    }
    public double getAmount() { return amount; }
    public String getCategory() { return category; }
    public abstract String getType();
}
class Income extends Transaction {
    public Income(double amount, String category) { super(amount, category); }
    @Override public String getType() { return "Income"; }
}
class Expense extends Transaction {
    public Expense(double amount, String category) { super(amount, category); }
    @Override public String getType() { return "Expense"; }
}
abstract class TransactionPage {
    public abstract Transaction create(double amount, String category);
}
class IncomePage extends TransactionPage {
    @Override public Transaction create(double amount, String category) {
        return new Income(amount, category);
    }
}
class ExpensePage extends TransactionPage {
    @Override public Transaction create(double amount, String category) {
        return new Expense(amount, category);
    }
}
interface ExpenseAlertPolicy {
    boolean shouldNotify(Transaction t);
    String message(Transaction t);
}
final class ThresholdExpenseAlertPolicy implements ExpenseAlertPolicy {
    private final double threshold;
    ThresholdExpenseAlertPolicy(double threshold) { this.threshold = threshold; }
    @Override
    public boolean shouldNotify(Transaction t) {
        return (t instanceof Expense) && t.getAmount() > threshold;
    }
    @Override
    public String message(Transaction t) {
        return "Big expense: " + t.getAmount() + " (" + t.getCategory() + ")";
    }
}
interface TransactionRepository {
    void save(int userId, Transaction t) throws SQLException;
    List<Transaction> loadAll(int userId) throws SQLException;
}
final class SqlTransactionRepository implements TransactionRepository {
    @Override
    public void save(int userId, Transaction t) throws SQLException {
        DatabaseHelper.insertTransaction(userId, t.getType(), t.getAmount(), t.getCategory());
    }
    @Override
    public List<Transaction> loadAll(int userId) throws SQLException {
        List<Transaction> list = new ArrayList<>();
        List<String> rows = DatabaseHelper.getTransactions(userId);
        for (String s : rows) {
            String[] parts = s.split(" \\| ");
            if (parts.length != 3) continue;
            String type = parts[0];
            double amount = Double.parseDouble(parts[1]);
            String category = parts[2];
            if ("Income".equals(type)) list.add(new Income(amount, category));
            else list.add(new Expense(amount, category));
        }
        return list;
    }
}
final class TransactionManager {
    private final List<Transaction> transactions = new ArrayList<>();
    private final HeartHome notifier;
    private final TransactionRepository repo;
    private final ExpenseAlertPolicy alertPolicy;
    private final int userId;
    public TransactionManager(HeartHome notifier, TransactionRepository repo,
                              ExpenseAlertPolicy alertPolicy, int userId) throws SQLException {
        this.notifier = notifier;
        this.repo = repo;
        this.alertPolicy = alertPolicy;
        this.userId = userId;
        transactions.addAll(repo.loadAll(userId));
    }
    public void addTransaction(Transaction t) {
        transactions.add(t);
        try { repo.save(userId, t); } catch (SQLException e) { e.printStackTrace(); }
        if (alertPolicy.shouldNotify(t)) notifier.notifyHeart(alertPolicy.message(t));
    }
    public List<Transaction> getTransactions() { return List.copyOf(transactions); }
    public void printAll() {
        System.out.println("All transactions");
        for (Transaction t : transactions) {
            System.out.println(t.getType() + " | " + t.getAmount() + " | " + t.getCategory());
        }
    }
}
final class MonthlyAnalysis {
    public void analyze(List<Transaction> list) {
        double income = 0, expense = 0;
        for (Transaction t : list) {
            if (t instanceof Income) income += t.getAmount();
            else expense += t.getAmount();
        }
        double balance = income - expense;
        System.out.println("Monthly analysis");
        System.out.println("Total income: " + income);
        System.out.println("Total expenses: " + expense);
        System.out.println("Remainder: " + balance);
    }
}
final class AddTransactionCommand implements Command {
    private final TransactionManager manager;
    private final Transaction t;
    AddTransactionCommand(TransactionManager manager, Transaction t) {
        this.manager = manager;
        this.t = t;
    }
    @Override
    public void execute() {
        manager.addTransaction(t);
    }
}
final class FinanceTrackerConsole {
    private final ConsoleIO io;
    private final TransactionManager manager;
    private final CommandInvoker invoker = new CommandInvoker();
    FinanceTrackerConsole(ConsoleIO io, TransactionManager manager) {
        this.io = io;
        this.manager = manager;
    }
    void run() {
        while (true) {
            io.println("\n=== FINANCE TRACKER ===");
            io.println("1. Add income");
            io.println("2. Add expense");
            io.println("3. Show all transactions");
            io.println("4. Monthly analysis");
            io.println("0. Back");
            int cmd = io.readInt("> ");
            if (cmd == 0) return;
            switch (cmd) {
                case 1 -> {
                    double a = io.readDouble("Amount: ");
                    String c = io.readLine("Category: ");
                    invoker.run(new AddTransactionCommand(manager, new IncomePage().create(a, c)));
                }
                case 2 -> {
                    double a = io.readDouble("Amount: ");
                    String c = io.readLine("Category: ");
                    invoker.run(new AddTransactionCommand(manager, new ExpensePage().create(a, c)));
                }
                case 3 -> manager.printAll();
                case 4 -> new MonthlyAnalysis().analyze(manager.getTransactions());
                default -> io.println("Invalid!");
            }
        }
    }
}
public class FinanceMain {
    public static void run(ConsoleIO io) {
        try {
            DatabaseHelper.connect();
            int userId = DatabaseHelper.getOrCreateUser("default_user");
            Notifier notifier = new Notifier();
            notifier.addHeart(new NotificationService());
            TransactionRepository repo = new SqlTransactionRepository();
            ExpenseAlertPolicy policy = new ThresholdExpenseAlertPolicy(50000);
            TransactionManager manager = new TransactionManager(notifier, repo, policy, userId);
            new FinanceTrackerConsole(io, manager).run();
        } catch (SQLException e) {
            e.printStackTrace();
        } finally {
            try { DatabaseHelper.disconnect(); } catch (SQLException e) { e.printStackTrace(); }
        }
    }
}
