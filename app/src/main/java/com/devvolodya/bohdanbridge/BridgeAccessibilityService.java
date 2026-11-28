package com.devvolodya.bohdanbridge;

import android.accessibilityservice.AccessibilityService;
import android.os.Bundle;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.Locale;

public class BridgeAccessibilityService extends AccessibilityService {
    private static volatile BridgeAccessibilityService instance;

    public static boolean isConnected() {
        return instance != null;
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
    }

    @Override
    public boolean onUnbind(android.content.Intent intent) {
        instance = null;
        return super.onUnbind(intent);
    }

    @Override
    public void onAccessibilityEvent(android.view.accessibility.AccessibilityEvent event) {
        // Events are intentionally not recorded or transmitted.
    }

    @Override
    public void onInterrupt() {
        // No background action is running.
    }

    public static String clickVisibleText(String requestedText) {
        BridgeAccessibilityService service = instance;
        if (service == null) return "Управление отключено. Включи Bohdan Bridge в настройках специальных возможностей.";
        if (requestedText == null || requestedText.trim().isEmpty()) return "Не указан текст элемента.";
        AccessibilityNodeInfo root = service.getRootInActiveWindow();
        if (root == null) return "Не удалось получить активное окно.";
        boolean clicked = findAndClick(root, requestedText.trim().toLowerCase(Locale.ROOT));
        return clicked ? "Нажат элемент: " + requestedText : "Элемент не найден или недоступен для нажатия: " + requestedText;
    }

    private static boolean findAndClick(AccessibilityNodeInfo node, String target) {
        if (node == null) return false;
        CharSequence text = node.getText();
        CharSequence description = node.getContentDescription();
        String value = text != null ? text.toString().toLowerCase(Locale.ROOT) : "";
        String desc = description != null ? description.toString().toLowerCase(Locale.ROOT) : "";
        if (value.equals(target) || desc.equals(target) ||
                (!target.isEmpty() && (value.contains(target) || desc.contains(target)))) {
            AccessibilityNodeInfo current = node;
            for (int i = 0; current != null && i < 6; i++) {
                if (current.isClickable() && current.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true;
                current = current.getParent();
            }
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            if (findAndClick(node.getChild(i), target)) return true;
        }
        return false;
    }

    public static String enterText(String text) {
        BridgeAccessibilityService service = instance;
        if (service == null) return "Управление отключено.";
        AccessibilityNodeInfo root = service.getRootInActiveWindow();
        if (root == null) return "Не удалось получить активное окно.";
        AccessibilityNodeInfo field = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
        if (field == null) field = findEditable(root);
        if (field == null) return "Поле ввода не найдено. Сначала открой нужное поле.";
        Bundle args = new Bundle();
        args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text == null ? "" : text);
        boolean ok = field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args);
        return ok ? "Текст введён в активное поле." : "Android не разрешил изменить это поле.";
    }

    private static AccessibilityNodeInfo findEditable(AccessibilityNodeInfo node) {
        if (node == null) return null;
        if (node.isEditable() && node.isEnabled()) return node;
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo found = findEditable(node.getChild(i));
            if (found != null) return found;
        }
        return null;
    }

    public static String scroll(String direction) {
        BridgeAccessibilityService service = instance;
        if (service == null) return "Управление отключено.";
        AccessibilityNodeInfo root = service.getRootInActiveWindow();
        if (root == null) return "Не удалось получить активное окно.";
        int action = "up".equalsIgnoreCase(direction)
                ? AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
                : AccessibilityNodeInfo.ACTION_SCROLL_FORWARD;
        boolean ok = scrollNode(root, action);
        return ok ? "Прокрутка выполнена." : "Прокручиваемый элемент не найден.";
    }

    private static boolean scrollNode(AccessibilityNodeInfo node, int action) {
        if (node == null) return false;
        if (node.isScrollable() && node.performAction(action)) return true;
        for (int i = 0; i < node.getChildCount(); i++) {
            if (scrollNode(node.getChild(i), action)) return true;
        }
        return false;
    }

    public static String goHome() {
        BridgeAccessibilityService service = instance;
        if (service == null) return "Управление отключено.";
        boolean ok = service.performGlobalAction(GLOBAL_ACTION_HOME);
        return ok ? "Открыт главный экран." : "Android отклонил команду HOME.";
    }
}
