package io.github.singlerr.boombox.cinematic;

import java.util.ArrayDeque;
import java.util.Deque;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * Undo/redo stack of project snapshots. Snapshots are serialized JSON so edits are isolated from
 * later mutations of the live project object.
 */
public final class ProjectHistory {
    public static final int DEFAULT_LIMIT = 64;
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

    private final int limit;
    private final Deque<String> undoStack = new ArrayDeque<>();
    private final Deque<String> redoStack = new ArrayDeque<>();

    public ProjectHistory() {
        this(DEFAULT_LIMIT);
    }

    public ProjectHistory(int limit) {
        if (limit < 1) {
            throw new IllegalArgumentException("History limit must be >= 1");
        }
        this.limit = limit;
    }

    /** Records the state before an edit. Any redo states are discarded. */
    public void push(CinematicProject current) {
        if (current == null) {
            return;
        }
        undoStack.push(GSON.toJson(current.toJson()));
        while (undoStack.size() > limit) {
            undoStack.removeLast();
        }
        redoStack.clear();
    }

    public boolean canUndo() {
        return !undoStack.isEmpty();
    }

    public boolean canRedo() {
        return !redoStack.isEmpty();
    }

    public CinematicProject undo(CinematicProject current) {
        if (undoStack.isEmpty()) {
            return null;
        }
        if (current != null) {
            redoStack.push(GSON.toJson(current.toJson()));
        }
        return parse(undoStack.pop());
    }

    public CinematicProject redo(CinematicProject current) {
        if (redoStack.isEmpty()) {
            return null;
        }
        if (current != null) {
            undoStack.push(GSON.toJson(current.toJson()));
        }
        return parse(redoStack.pop());
    }

    public void clear() {
        undoStack.clear();
        redoStack.clear();
    }

    public int undoSize() {
        return undoStack.size();
    }

    public int redoSize() {
        return redoStack.size();
    }

    private static CinematicProject parse(String json) {
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        return CinematicProject.fromJson(root);
    }
}
