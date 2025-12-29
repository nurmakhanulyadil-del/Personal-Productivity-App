package ru.tgbot;
import java.util.*;

enum HabitStatus {
    COMPLETED,
    HALF_DONE
}
final class HabitDone {
    final String name;
    final HabitStatus status;

    HabitDone(String name, HabitStatus status) {
        this.name = name;
        this.status = status;
    }
    @Override
    public String toString() {
        return name + " (" + (status == HabitStatus.COMPLETED ? "completed" : "half done") + ")";
    }
}
interface ProgressStrategy {
    int percent(List<HabitDone> done, int activeCount);
}
final class WeightedProgressStrategy implements ProgressStrategy {
    @Override
    public int percent(List<HabitDone> done, int activeCount) {
        int total = activeCount + done.size();
        if (total == 0) return 0;

        double score = 0.0;
        for (HabitDone d : done) {
            score += (d.status == HabitStatus.COMPLETED ? 1.0 : 0.5);
        }
        return (int) Math.round((score * 100.0) / total);
    }
}
interface TipsProvider {
    String randomTip();
}
final class StaticHabitTipsProvider implements TipsProvider {
    private final List<String> tips = List.of(
            "Make it tiny: 2 pages / 5 min / 1 task.",
            "Never miss twice: skipping 1 day is ok, not 2.",
            "Easy mode: do the smallest version instead of skipping."
    );
    private final Random random = new Random();
    @Override
    public String randomTip() {
        return "Tip: " + tips.get(random.nextInt(tips.size()));
    }
}
interface HabitStore {
    void add(String habit);
    String removeLast();
    boolean replace(int index, String habit);
    String peekLast();
    HabitDone finishLast(HabitStatus status);
    List<String> active();
    List<HabitDone> done();
}
final class InMemoryHabitStore implements HabitStore {
    private final List<String> active = new ArrayList<>();
    private final List<HabitDone> done = new ArrayList<>();
    @Override public void add(String habit) { active.add(habit); }
    @Override public String removeLast() {
        return active.isEmpty() ? null : active.remove(active.size() - 1);
    }
    @Override public boolean replace(int index, String habit) {
        if (index < 0 || index >= active.size()) return false;
        active.set(index, habit);
        return true;
    }
    @Override public String peekLast() {
        return active.isEmpty() ? null : active.get(active.size() - 1);
    }
    @Override public HabitDone finishLast(HabitStatus status) {
        if (active.isEmpty()) return null;
        String h = active.remove(active.size() - 1);
        HabitDone d = new HabitDone(h, status);
        done.add(d);
        return d;
    }
    @Override public List<String> active() { return List.copyOf(active); }
    @Override public List<HabitDone> done() { return List.copyOf(done); }
}
final class HabitService {
    private final HabitStore store;
    private final ProgressStrategy progressStrategy;
    private final HeartHome notifier;
    HabitService(HabitStore store, ProgressStrategy progressStrategy, HeartHome notifier) {
        this.store = store;
        this.progressStrategy = progressStrategy;
        this.notifier = notifier;
    }
    void addHabit(String name) { store.add(name); }
    void removeLastHabit() { store.removeLast(); }
    void changeHabit(int index, String newText) { store.replace(index, newText); }
    String nextHabit() { return store.peekLast(); }
    void finish(HabitStatus status) {
        HabitDone d = store.finishLast(status);
        if (d != null) notifier.notifyHeart("Habit finished: " + d);
    }
    HabitReport report(TipsProvider tips) {
        int percent = progressStrategy.percent(store.done(), store.active().size());
        return new HabitReport(percent, store.done(), tips.randomTip());
    }
    List<String> activeHabits() { return store.active(); }
}
final class HabitReport {
    final int percent;
    final List<HabitDone> done;
    final String tip;
    HabitReport(int percent, List<HabitDone> done, String tip) {
        this.percent = percent;
        this.done = done;
        this.tip = tip;
    }
}
final class AddHabitCommand implements Command {
    private final HabitService service;
    private final String name;
    AddHabitCommand(HabitService service, String name) { this.service = service; this.name = name; }
    @Override public void execute() { service.addHabit(name); }
}
final class RemoveHabitCommand implements Command {
    private final HabitService service;
    RemoveHabitCommand(HabitService service) { this.service = service; }
    @Override public void execute() { service.removeLastHabit(); }
}
final class ChangeHabitCommand implements Command {
    private final HabitService service;
    private final int idx;
    private final String text;
    ChangeHabitCommand(HabitService service, int idx, String text) { this.service = service; this.idx = idx; this.text = text; }
    @Override public void execute() { service.changeHabit(idx, text); }
}
final class FinishHabitCommand implements Command {
    private final HabitService service;
    private final HabitStatus status;
    FinishHabitCommand(HabitService service, HabitStatus status) { this.service = service; this.status = status; }
    @Override public void execute() { service.finish(status); }
}
final class HabitTrackerConsole {
    private final ConsoleIO io;
    private final HabitService service;
    private final TipsProvider tips;
    private final CommandInvoker invoker = new CommandInvoker();
    HabitTrackerConsole(ConsoleIO io, HabitService service, TipsProvider tips) {
        this.io = io;
        this.service = service;
        this.tips = tips;
    }
    void run() {
        while (true) {
            io.println("=== Habit Tracker ===");
            io.println("1. Add habit");
            io.println("2. Remove last habit");
            io.println("3. Change habit by index");
            io.println("4. Finish current habit");
            io.println("5. Show report");
            io.println("0. Back");
            int choice = io.readInt("Your choice: ");
            switch (choice) {
                case 1 -> {
                    String habit = io.readLine("Enter habit name: ");
                    invoker.run(new AddHabitCommand(service, habit));
                    io.println("Habit added.\n");
                }
                case 2 -> {
                    invoker.run(new RemoveHabitCommand(service));
                    io.println("Done.\n");
                }
                case 3 -> {
                    List<String> active = service.activeHabits();
                    if (active.isEmpty()) {
                        io.println("No habits to change.\n");
                        break;
                    }
                    io.println("Current habits:");
                    for (int i = 0; i < active.size(); i++) io.println(i + ": " + active.get(i));

                    int idx = io.readInt("Enter index: ");
                    String text = io.readLine("Enter new habit text: ");
                    invoker.run(new ChangeHabitCommand(service, idx, text));
                    io.println("Done.\n");
                }
                case 4 -> {
                    String next = service.nextHabit();
                    if (next == null) {
                        io.println("No active habits to finish.\n");
                        break;
                    }
                    io.println("Your next task: " + next);
                    io.println("1. Completed successfully");
                    io.println("2. Half done");
                    int p = io.readInt("> ");
                    HabitStatus status = (p == 1) ? HabitStatus.COMPLETED : HabitStatus.HALF_DONE;
                    invoker.run(new FinishHabitCommand(service, status));
                    io.println("");
                }
                case 5 -> {
                    HabitReport r = service.report(tips);
                    io.println("You completed " + r.percent + "/100");
                    for (HabitDone h : r.done) io.println("-- " + h);
                    io.println(r.tip + "\n");
                }
                case 0 -> { return; }
                default -> io.println("Unknown command.\n");
            }
        }
    }
}
public class HabitMain {
    public static void run(ConsoleIO io) {
        Notifier notifier = new Notifier();
        notifier.addHeart(new NotificationService());
        HabitStore store = new InMemoryHabitStore();
        ProgressStrategy progressStrategy = new WeightedProgressStrategy();
        HabitService service = new HabitService(store, progressStrategy, notifier);
        TipsProvider tips = new StaticHabitTipsProvider();
        new HabitTrackerConsole(io, service, tips).run();
    }
}
