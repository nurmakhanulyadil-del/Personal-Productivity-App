package ru.tgbot;
import java.sql.SQLException;
import java.util.*;

enum MealType {
    BREAKFAST("Breakfast"),
    LUNCH("Lunch"),
    DINNER("Dinner"),
    SNACKS("Snacks");
    private final String dbName;
    MealType(String dbName) { this.dbName = dbName; }
    public String dbName() { return dbName; }
}
final class Product {
    private final int id;
    private final String group;
    private final String name;
    private final int kcal;
    private final int carbs;
    private final int fat;
    private final int protein;
    public Product(int id, String group, String name, int kcal, int carbs, int fat, int protein) {
        this.id = id;
        this.group = group;
        this.name = name;
        this.kcal = kcal;
        this.carbs = carbs;
        this.fat = fat;
        this.protein = protein;
    }
    public int id() { return id; }
    public String group() { return group; }
    public String name() { return name; }
    public int kcal() { return kcal; }
    public int carbs() { return carbs; }
    public int fat() { return fat; }
    public int protein() { return protein; }
}
final class FoodTotals {
    final int kcal;
    final int protein;
    final int fat;
    final int carbs;
    FoodTotals(int kcal, int protein, int fat, int carbs) {
        this.kcal = kcal;
        this.protein = protein;
        this.fat = fat;
        this.carbs = carbs;
    }
}
interface TotalsStrategy {
    FoodTotals compute(EnumMap<MealType, List<Integer>> meals, ProductCatalog catalog);
}
final class DailyTotalsStrategy implements TotalsStrategy {
    @Override
    public FoodTotals compute(EnumMap<MealType, List<Integer>> meals, ProductCatalog catalog) {
        int kcal = 0, p = 0, f = 0, c = 0;
        for (MealType mt : MealType.values()) {
            List<Integer> ids = meals.get(mt);
            if (ids == null) continue;
            for (int productId : ids) {
                Product prod = catalog.byId(productId);
                if (prod == null) continue;
                kcal += prod.kcal();
                p += prod.protein();
                f += prod.fat();
                c += prod.carbs();
            }
        }
        return new FoodTotals(kcal, p, f, c);
    }
}
interface FoodAlertPolicy {
    boolean shouldNotify(FoodTotals totals);
    String message(FoodTotals totals);
}
final class CalorieLimitPolicy implements FoodAlertPolicy {
    private final int limit;
    CalorieLimitPolicy(int limit) { this.limit = limit; }
    @Override public boolean shouldNotify(FoodTotals t) { return t.kcal > limit; }
    @Override public String message(FoodTotals t) {
        return "Calories limit exceeded: " + t.kcal + " / " + limit;
    }
}
interface ProductRepository {
    List<Product> loadOrSeedDefaults() throws SQLException;
}
final class SqlProductRepository implements ProductRepository {
    @Override
    public List<Product> loadOrSeedDefaults() throws SQLException {
        List<String[]> products = DatabaseHelper.getProducts();
        if (products.isEmpty()) {
            seedDefaults();
            products = DatabaseHelper.getProducts();
        }
        List<Product> result = new ArrayList<>();
        for (String[] p : products) {
            int id = Integer.parseInt(p[0]);
            String group = p[1];
            String name = p[2];
            int kcal = Integer.parseInt(p[3]);
            int carbs = Integer.parseInt(p[4]);
            int fat = Integer.parseInt(p[5]);
            int protein = Integer.parseInt(p[6]);
            result.add(new Product(id, group, name, kcal, carbs, fat, protein));
        }
        return result;
    }
    private void seedDefaults() throws SQLException {
        String[] groups = {"SNACKS", "LIGHT SNACKS / SMALL MEALS", "FIRST COURSES / SOUPS", "MAIN DISHES", "FRUITS & VEGETABLES"};
        String[] names = {"Rye croutons", "Salted crackers", "Unsweetened popcorn",
                "Plain yogurt", "Cottage cheese 5%", "Greek yogurt 2%",
                "Classic borscht", "Chicken soup", "Pumpkin cream soup",
                "Chicken breast", "Boiled buckwheat", "White rice",
                "Apple", "Banana", "Orange"};
        int[] kcals = {350,430,380,65,120,70,55,40,70,165,110,130,47,95,43};
        int[] carbs = {60,70,75,4,3,3,7,2,10,0,21,28,12,22,9};
        int[] fats  = {5,12,4,3,5,2,2,1,3,4,1,0,0,0,0};
        int[] proteins = {10,8,12,5,17,10,3,6,2,31,4,2,0,1,1};
        for (int i = 0; i < names.length; i++) {
            String group = groups[i / 3];
            DatabaseHelper.insertProduct(group, names[i], kcals[i], carbs[i], fats[i], proteins[i]);
        }
    }
}
interface MealRepository {
    List<Integer> loadMealProductIds(int userId, MealType meal) throws SQLException;
    void addMealProduct(int userId, MealType meal, int productId) throws SQLException;
}
final class SqlMealRepository implements MealRepository {
    @Override
    public List<Integer> loadMealProductIds(int userId, MealType meal) throws SQLException {
        return new ArrayList<>(DatabaseHelper.getMeals(userId, meal.dbName()));
    }
    @Override
    public void addMealProduct(int userId, MealType meal, int productId) throws SQLException {
        DatabaseHelper.insertMeal(userId, meal.dbName(), productId);
    }
}
final class ProductCatalog {
    private final List<Product> products;
    private final List<String> groups;
    private final Map<Integer, Product> byId;
    ProductCatalog(List<Product> products) {
        this.products = List.copyOf(products);
        LinkedHashSet<String> g = new LinkedHashSet<>();
        Map<Integer, Product> map = new HashMap<>();
        for (Product p : products) {
            g.add(p.group());
            map.put(p.id(), p);
        }
        this.groups = List.copyOf(g);
        this.byId = map;
    }
    List<String> groups() { return groups; }
    List<Product> productsInGroup(String group) {
        List<Product> list = new ArrayList<>();
        for (Product p : products) if (p.group().equals(group)) list.add(p);
        return list;
    }
    Product byId(int id) { return byId.get(id); }
}
final class FoodService {
    private final ProductCatalog catalog;
    private final MealRepository mealRepo;
    private final TotalsStrategy totalsStrategy;
    private final HeartHome notifier;
    private final FoodAlertPolicy alertPolicy;
    private final EnumMap<MealType, List<Integer>> meals = new EnumMap<>(MealType.class);
    FoodService(int userId,
                ProductCatalog catalog,
                MealRepository mealRepo,
                TotalsStrategy totalsStrategy,
                HeartHome notifier,
                FoodAlertPolicy alertPolicy) throws SQLException {
        this.catalog = catalog;
        this.mealRepo = mealRepo;
        this.totalsStrategy = totalsStrategy;
        this.notifier = notifier;
        this.alertPolicy = alertPolicy;
        for (MealType mt : MealType.values()) {
            meals.put(mt, mealRepo.loadMealProductIds(userId, mt));
        }
    }
    List<String> groups() { return catalog.groups(); }
    List<Product> productsInGroup(String group) { return catalog.productsInGroup(group); }
    void addToMeal(int userId, MealType meal, int productId) throws SQLException {
        meals.get(meal).add(productId);
        mealRepo.addMealProduct(userId, meal, productId);
        FoodTotals totals = calculateTotals();
        if (alertPolicy.shouldNotify(totals)) {
            notifier.notifyHeart(alertPolicy.message(totals));
        }
    }
    FoodTotals calculateTotals() { return totalsStrategy.compute(meals, catalog); }
    String describeMeal(MealType meal) {
        List<Integer> ids = meals.get(meal);
        if (ids == null || ids.isEmpty()) return "[]";
        List<String> names = new ArrayList<>();
        for (int id : ids) {
            Product p = catalog.byId(id);
            names.add(p == null ? ("#" + id) : p.name());
        }
        return names.toString();
    }
}
final class AddMealCommand implements Command {
    private final FoodService service;
    private final int userId;
    private final MealType meal;
    private final int productId;
    AddMealCommand(FoodService service, int userId, MealType meal, int productId) {
        this.service = service;
        this.userId = userId;
        this.meal = meal;
        this.productId = productId;
    }
    @Override
    public void execute() {
        try {
            service.addToMeal(userId, meal, productId);
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }
}
final class FoodTrackerConsole {
    private final ConsoleIO io;
    private final FoodService service;
    private final int userId;
    private final CommandInvoker invoker = new CommandInvoker();
    FoodTrackerConsole(ConsoleIO io, FoodService service, int userId) {
        this.io = io;
        this.service = service;
        this.userId = userId;
    }
    void run() {
        while (true) {
            io.println("\n=== FOOD TRACKER ===");
            io.println("1. Add Breakfast");
            io.println("2. Add Lunch");
            io.println("3. Add Dinner");
            io.println("4. Add Snacks");
            io.println("5. Back");
            io.println("6. Calculate Total Kcal / P / F / C");
            int choice = io.readInt("Choose: ");
            switch (choice) {
                case 1 -> addFlow(MealType.BREAKFAST);
                case 2 -> addFlow(MealType.LUNCH);
                case 3 -> addFlow(MealType.DINNER);
                case 4 -> addFlow(MealType.SNACKS);
                case 5 -> { return; }
                case 6 -> showTotals();
                default -> io.println("Wrong input. Try again.");
            }
        }
    }
    private void addFlow(MealType meal) {
        Integer productId = pickProductId();
        if (productId == null) return;

        invoker.run(new AddMealCommand(service, userId, meal, productId));
        io.println(meal.dbName() + " saved: " + service.describeMeal(meal));
    }
    private Integer pickProductId() {
        List<String> groups = service.groups();
        if (groups.isEmpty()) {
            io.println("No groups/products found.");
            return null;
        }
        io.println("\n=== Menu ===");
        for (int i = 0; i < groups.size(); i++) io.println((i + 1) + ". " + groups.get(i));
        io.println((groups.size() + 1) + ". Back");
        int gChoice = io.readInt("> ");
        if (gChoice == groups.size() + 1) return null;
        if (gChoice < 1 || gChoice > groups.size()) { io.println("Invalid group."); return null; }
        String group = groups.get(gChoice - 1);
        List<Product> products = service.productsInGroup(group);
        if (products.isEmpty()) { io.println("No products in this group."); return null; }
        io.println("Choose product:");
        for (int i = 0; i < products.size(); i++) {
            Product p = products.get(i);
            io.println((i + 1) + ". " + p.name() + " (kcal " + p.kcal() + ")");
        }
        io.println((products.size() + 1) + ". Back");
        int pChoice = io.readInt("> ");
        if (pChoice == products.size() + 1) return null;
        if (pChoice < 1 || pChoice > products.size()) { io.println("Invalid product."); return null; }
        return products.get(pChoice - 1).id(); // productId
    }
    private void showTotals() {
        FoodTotals t = service.calculateTotals();
        io.println("\n===== DAILY TOTAL =====");
        io.println("Calories: " + t.kcal);
        io.println("Protein:  " + t.protein);
        io.println("Fat:      " + t.fat);
        io.println("Carbs:    " + t.carbs);
    }
}
public class FoodMain {
    public static void run(ConsoleIO io) {
        try {
            DatabaseHelper.connect();
            int userId = DatabaseHelper.getOrCreateUser("default_user");
            ProductRepository productRepo = new SqlProductRepository();
            ProductCatalog catalog = new ProductCatalog(productRepo.loadOrSeedDefaults());
            MealRepository mealRepo = new SqlMealRepository();
            Notifier notifier = new Notifier();
            notifier.addHeart(new NotificationService());
            TotalsStrategy totalsStrategy = new DailyTotalsStrategy();
            FoodAlertPolicy policy = new CalorieLimitPolicy(2500);
            FoodService service = new FoodService(userId, catalog, mealRepo, totalsStrategy, notifier, policy);
            new FoodTrackerConsole(io, service, userId).run();
        } catch (SQLException e) {
            e.printStackTrace();
        } finally {
            try { DatabaseHelper.disconnect(); } catch (SQLException e) { e.printStackTrace(); }
        }
    }
}