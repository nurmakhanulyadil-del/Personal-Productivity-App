package ru.tgbot;
import java.util.*;

final class TimerService {
    private final TimerContext ctx = new TimerContext();
    public boolean start() { return ctx.start(); }
    public Long stopSeconds() { return ctx.stop(); }
    public void reset() { ctx.reset(); }
    private static final class TimerContext {
        private long startTime;
        private TimerState state = new StoppedState();
        boolean start() { return state.start(this); }
        Long stop() { return state.stop(this); }
        void reset() { state.reset(this); }
        void setState(TimerState s) { this.state = s; }
        void markStartNow() { this.startTime = System.currentTimeMillis(); }
        long secondsSinceStart() { return (System.currentTimeMillis() - startTime) / 1000; }
    }
    private interface TimerState {
        boolean start(TimerContext c);
        Long stop(TimerContext c);
        void reset(TimerContext c);
    }
    private static final class StoppedState implements TimerState {
        @Override public boolean start(TimerContext c) {
            c.markStartNow();
            c.setState(new RunningState());
            return true;
        }
        @Override public Long stop(TimerContext c) { return null; }
        @Override public void reset(TimerContext c) { }
    }
    private static final class RunningState implements TimerState {
        @Override public boolean start(TimerContext c) { return false; }
        @Override public Long stop(TimerContext c) {
            long sec = c.secondsSinceStart();
            c.setState(new StoppedState());
            return sec;
        }
        @Override public void reset(TimerContext c) { c.setState(new StoppedState()); }
    }
}
interface ProductivityTipsStrategy {
    String tip();
}
final class RandomTipsStrategy implements ProductivityTipsStrategy {
    private final String[] tips = {
            "Work in 25-minute Pomodoro cycles.",
            "Remove distractions from your desk.",
            "Set specific goals for each session.",
            "Take short breaks to avoid burnout.",
            "Track progress weekly."
    };
    private final Random random = new Random();
    @Override public String tip() {
        return "Tip: " + tips[random.nextInt(tips.length)];
    }
}
final class StatisticsService {
    private final List<Long> sessions = new ArrayList<>();
    public void addSession(long seconds) { sessions.add(seconds); }
    public long totalSeconds() {
        long sum = 0;
        for (long s : sessions) sum += s;
        return sum;
    }
    public double averageSeconds() {
        if (sessions.isEmpty()) return 0.0;
        return (double) totalSeconds() / sessions.size();
    }
    public boolean hasSessions() { return !sessions.isEmpty(); }
}
final class TaskService {
    private final List<String> tasks = new ArrayList<>();
    public void add(String t) { tasks.add(t); }
    public boolean remove(int idx) { if (idx < 0 || idx >= tasks.size()) return false; tasks.remove(idx); return true; }
    public boolean change(int idx, String t) { if (idx < 0 || idx >= tasks.size()) return false; tasks.set(idx, t); return true; }
    public List<String> list() { return List.copyOf(tasks); }
}
final class AddTaskCommand implements Command {
    private final TaskService service; private final String task;
    AddTaskCommand(TaskService service, String task) { this.service = service; this.task = task; }
    @Override public void execute() { service.add(task); }
}
final class RemoveTaskCommand implements Command {
    private final TaskService service; private final int idx;
    RemoveTaskCommand(TaskService service, int idx) { this.service = service; this.idx = idx; }
    @Override public void execute() { service.remove(idx); }
}
final class ChangeTaskCommand implements Command {
    private final TaskService service; private final int idx; private final String text;
    ChangeTaskCommand(TaskService service, int idx, String text) { this.service = service; this.idx = idx; this.text = text; }
    @Override public void execute() { service.change(idx, text); }
}
final class TimeTrackerConsole {
    private final ConsoleIO io;
    private final TimerService timer;
    private final TaskService tasks;
    private final StatisticsService stats;
    private final ProductivityTipsStrategy tips;
    private final HeartHome notifier;
    private final CommandInvoker invoker = new CommandInvoker();
    TimeTrackerConsole(ConsoleIO io, TimerService timer, TaskService tasks, StatisticsService stats,
                       ProductivityTipsStrategy tips, HeartHome notifier) {
        this.io = io;
        this.timer = timer;
        this.tasks = tasks;
        this.stats = stats;
        this.tips = tips;
        this.notifier = notifier;
    }
    void run() {
        while (true) {
            io.println("\n=== TIME TRACKER ===");
            io.println("1. Timer");
            io.println("2. Task Manager");
            io.println("3. Statistics & Tips");
            io.println("0. Back");
            int choice = io.readInt("Choose option: ");
            switch (choice) {
                case 1 -> timerMenu();
                case 2 -> taskMenu();
                case 3 -> statsMenu();
                case 0 -> { return; }
                default -> io.println("Invalid!");
            }
        }
    }
    private void timerMenu() {
        while (true) {
            io.println("\n--- TIMER ---");
            io.println("1. Start");
            io.println("2. Stop");
            io.println("3. Reset");
            io.println("0. Back");
            int c = io.readInt("Choose: ");
            switch (c) {
                case 1 -> io.println(timer.start() ? "Timer started!" : "Timer already running!");
                case 2 -> {
                    Long sec = timer.stopSeconds();
                    if (sec == null) io.println("Timer is not running!");
                    else {
                        stats.addSession(sec);
                        io.println("Timer stopped. Time: " + sec + " sec");
                        if (sec >= 3600) notifier.notifyHeart("Long session: " + sec + " sec. Take a break!");
                    }
                }
                case 3 -> { timer.reset(); io.println("Timer reset!"); }
                case 0 -> { return; }
                default -> io.println("Invalid!");
            }
        }
    }
    private void taskMenu() {
        while (true) {
            io.println("\n--- TASK MANAGER ---");
            io.println("1. Add Task");
            io.println("2. Remove Task");
            io.println("3. Change Task");
            io.println("4. List Tasks");
            io.println("0. Back");
            int c = io.readInt("Choose: ");
            switch (c) {
                case 1 -> {
                    String t = io.readLine("Enter new task: ");
                    invoker.run(new AddTaskCommand(tasks, t));
                    io.println("Task added!");
                }
                case 2 -> {
                    listTasks();
                    int idx = io.readInt("Remove index: ");
                    invoker.run(new RemoveTaskCommand(tasks, idx));
                    io.println("Done.");
                }
                case 3 -> {
                    listTasks();
                    int idx = io.readInt("Change index: ");
                    String t = io.readLine("New text: ");
                    invoker.run(new ChangeTaskCommand(tasks, idx, t));
                    io.println("Done.");
                }
                case 4 -> listTasks();
                case 0 -> { return; }
                default -> io.println("Invalid!");
            }
        }
    }
    private void listTasks() {
        io.println("\nTasks:");
        List<String> list = tasks.list();
        for (int i = 0; i < list.size(); i++) io.println(i + ". " + list.get(i));
    }
    private void statsMenu() {
        while (true) {
            io.println("\n--- STATISTICS & TIPS ---");
            io.println("1. Total Time");
            io.println("2. Average Session");
            io.println("3. Random Tip");
            io.println("0. Back");
            int c = io.readInt("Choose: ");
            switch (c) {
                case 1 -> io.println("Total tracked time: " + stats.totalSeconds() + " sec");
                case 2 -> io.println(stats.hasSessions() ? "Average session: " + stats.averageSeconds() + " sec" : "No sessions yet.");
                case 3 -> io.println(tips.tip());
                case 0 -> { return; }
                default -> io.println("Invalid!");
            }
        }
    }
}
public class TimeMain {
    public static void run(ConsoleIO io) {
        Notifier notifier = new Notifier();
        notifier.addHeart(new NotificationService());
        new TimeTrackerConsole(
                io,
                new TimerService(),
                new TaskService(),
                new StatisticsService(),
                new RandomTipsStrategy(),
                notifier
        ).run();
    }
}
