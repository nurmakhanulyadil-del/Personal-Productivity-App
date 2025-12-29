package ru.tgbot;
import java.util.*;

final class ConsoleIO {
    private final Scanner sc;
    public ConsoleIO(Scanner sc) {
        this.sc = sc;
    }
    public int readInt(String prompt) {
        while (true) {
            System.out.print(prompt);
            String line = sc.nextLine().trim();
            try {
                return Integer.parseInt(line);
            } catch (NumberFormatException e) {
                System.out.println("Please enter a number.");
            }
        }
    }
    public double readDouble(String prompt) {
        while (true) {
            System.out.print(prompt);
            String line = sc.nextLine().trim().replace(',', '.');
            try {
                return Double.parseDouble(line);
            } catch (NumberFormatException e) {
                System.out.println("Please enter a valid number.");
            }
        }
    }
    public String readLine(String prompt) {
        System.out.print(prompt);
        return sc.nextLine();
    }
    public void println(String s) {
        System.out.println(s);
    }
}
interface Heart {
    void update(String message);
}
interface HeartHome {
    void addHeart(Heart o);
    void notifyHeart(String msg);
}
final class Notifier implements HeartHome {
    private final List<Heart> observers = new ArrayList<>();
    @Override
    public void addHeart(Heart o) {
        observers.add(o);
    }
    @Override
    public void notifyHeart(String msg) {
        for (Heart o : observers) o.update(msg);
    }
}
final class NotificationService implements Heart {
    @Override
    public void update(String message) {
        System.out.println("[MESSAGE] " + message);
    }
}
final class TrackerFacade {
    private final ConsoleIO io;

    public TrackerFacade(ConsoleIO io) {
        this.io = io;
    }
    public void food() { FoodMain.run(io); }
    public void habit() { HabitMain.run(io); }
    public void time() { TimeMain.run(io); }
    public void finance() { FinanceMain.run(io); }
}
public class AppLauncher {
    public static void main(String[] args) {
        Scanner sc = new Scanner(System.in);
        ConsoleIO io = new ConsoleIO(sc);
        TrackerFacade facade = new TrackerFacade(io);
        while (true) {
            io.println("\n=== MAIN MENU ===");
            io.println("1. Food tracker");
            io.println("2. Habit tracker");
            io.println("3. Time tracker");
            io.println("4. Finance tracker");
            io.println("0. Exit");
            int c = io.readInt("> ");
            switch (c) {
                case 1 -> facade.food();
                case 2 -> facade.habit();
                case 3 -> facade.time();
                case 4 -> facade.finance();
                case 0 -> { io.println("Bye"); return; }
                default -> io.println("Invalid!");
            }
        }
    }
}
