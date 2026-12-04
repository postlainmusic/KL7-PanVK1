package com.postlain.framework;

import android.content.Context;
import android.graphics.Rect;
import android.os.Build;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityNodeProvider;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

/**
 * Host-owned accessibility-node bridge. The hosting View sets this provider
 * in getAccessibilityNodeProvider() and forwards semantic updates.
 * No AccessibilityService registration, overlay privilege or screen capture.
 */
public final class PostlainAndroidAccessibility extends AccessibilityNodeProvider {
    public interface ActionSink {
        boolean onAction(int nodeId, int action);
    }
    public static final class Node {
        public final int id, role;
        public final String title;
        public final Rect bounds;
        public final boolean focusable, focused;
        public Node(int id, int role, String title, Rect bounds,
                    boolean focusable, boolean focused) {
            this.id = id;
            this.role = role;
            this.title = title;
            this.bounds = new Rect(bounds);
            this.focusable = focusable;
            this.focused = focused;
        }
    }
    private final View owner;
    private final ActionSink sink;
    private final Map<Integer, Node> nodes = new HashMap<>();
    public PostlainAndroidAccessibility(View owner, ActionSink sink) {
        if (owner == null || sink == null) throw new IllegalArgumentException();
        this.owner = owner;
        this.sink = sink;
    }
    public void replaceNodes(java.util.List<Node> changes) {
        nodes.clear();
        for (Node node : changes) {
            if (node.id > 0 && node.title != null) nodes.put(node.id, node);
        }
        owner.invalidate();
        owner.sendAccessibilityEvent(
            android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED);
    }
    @Override public AccessibilityNodeInfo createAccessibilityNodeInfo(int id) {
        if (id == View.NO_ID) {
            AccessibilityNodeInfo root = AccessibilityNodeInfo.obtain(owner);
            for (int child : nodes.keySet()) root.addChild(owner, child);
            return root;
        }
        Node node = nodes.get(id);
        if (node == null) return null;
        AccessibilityNodeInfo info = AccessibilityNodeInfo.obtain(owner, id);
        info.setText(node.title);
        info.setClassName(node.role == 5 ? "android.widget.Button" : "android.view.View");
        info.setBoundsInParent(node.bounds);
        info.setVisibleToUser(true);
        info.setFocusable(node.focusable);
        info.setFocused(node.focused);
        if (node.focusable)
            info.addAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS);
        info.addAction(AccessibilityNodeInfo.ACTION_CLICK);
        return info;
    }
    @Override public boolean performAction(int id, int action,
                     android.os.Bundle arguments) {
        if (!nodes.containsKey(id)) return false;
        return sink.onAction(id, action);
    }
}
