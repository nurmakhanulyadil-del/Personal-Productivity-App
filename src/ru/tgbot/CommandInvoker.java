package ru.tgbot;
import java.util.ArrayDeque;
import java.util.Deque;

public final class CommandInvoker {
    private final Deque<Command> history = new ArrayDeque<>();
    public void run(Command c) {
        c.execute();
        history.push(c);
    }
    public boolean undoLast() {
        if (history.isEmpty()) return false;
        Command c = history.pop();
        try {
            c.undo();
            return true;
        } catch (UnsupportedOperationException e) {
            return false;
        }
    }
}