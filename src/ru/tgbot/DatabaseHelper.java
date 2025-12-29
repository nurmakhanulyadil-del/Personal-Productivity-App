package ru.tgbot;
import java.sql.SQLException;
import java.util.*;

public final class DatabaseHelper {
    private static boolean connected = false;
    private static int nextUserId = 1;
    private static final Map<String, Integer> users = new HashMap<>();
    private static int nextProductId = 1;
    private static final List<String[]> products = new ArrayList<>();
    private static final Map<Integer, Map<String, List<Integer>>> meals = new HashMap<>();
    private static final Map<Integer, List<String>> transactions = new HashMap<>();
    private DatabaseHelper() {}
    public static void connect() throws SQLException {
        connected = true;
    }
    public static void disconnect() throws SQLException {
        connected = false;
    }
    private static void ensureConnected() throws SQLException {
        if (!connected) {
            throw new SQLException("Database is not connected. Call DatabaseHelper.connect() first.");
        }
    }
    public static int getOrCreateUser(String username) throws SQLException {
        ensureConnected();
        Integer id = users.get(username);
        if (id != null) return id;

        int newId = nextUserId++;
        users.put(username, newId);
        return newId;
    }
    public static void insertProduct(String group, String name, int kcal, int carbs, int fat, int protein) throws SQLException {
        ensureConnected();
        String[] row = new String[] {
                String.valueOf(nextProductId++),
                group,
                name,
                String.valueOf(kcal),
                String.valueOf(carbs),
                String.valueOf(fat),
                String.valueOf(protein)
        };
        products.add(row);
    }
    public static List<String[]> getProducts() throws SQLException {
        ensureConnected();
        List<String[]> copy = new ArrayList<>();
        for (String[] p : products) copy.add(Arrays.copyOf(p, p.length));
        return copy;
    }
    public static void insertMeal(int userId, String mealType, int productId) throws SQLException {
        ensureConnected();
        meals.putIfAbsent(userId, new HashMap<>());
        Map<String, List<Integer>> byType = meals.get(userId);
        byType.putIfAbsent(mealType, new ArrayList<>());
        byType.get(mealType).add(productId);
    }
    public static List<Integer> getMeals(int userId, String mealType) throws SQLException {
        ensureConnected();
        Map<String, List<Integer>> byType = meals.get(userId);
        if (byType == null) return new ArrayList<>();
        List<Integer> list = byType.get(mealType);
        if (list == null) return new ArrayList<>();
        return new ArrayList<>(list);
    }
    public static void insertTransaction(int userId, String type, double amount, String category) throws SQLException {
        ensureConnected();
        transactions.putIfAbsent(userId, new ArrayList<>());
        transactions.get(userId).add(type + " | " + amount + " | " + category);
    }
    public static List<String> getTransactions(int userId) throws SQLException {
        ensureConnected();
        List<String> list = transactions.get(userId);
        if (list == null) return new ArrayList<>();
        return new ArrayList<>(list);
    }
}
