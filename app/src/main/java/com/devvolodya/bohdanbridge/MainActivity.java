package com.devvolodya.bohdanbridge;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private static final String PREFS = "bohdan_bridge_settings";
    private static final String DEFAULT_MODEL = "gpt-4.1-mini";
    private static final int BG = Color.rgb(14, 7, 12);
    private static final int PANEL = Color.rgb(29, 13, 21);
    private static final int RED = Color.rgb(255, 36, 72);
    private static final int WHITE = Color.WHITE;
    private static final int MUTED = Color.rgb(190, 170, 180);

    private final ExecutorService network = Executors.newSingleThreadExecutor();
    private final JSONArray conversation = new JSONArray();
    private SharedPreferences prefs;
    private LinearLayout chatColumn;
    private ScrollView chatScroll;
    private EditText messageInput;
    private TextView statusView;
    private Button sendButton;

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        buildUi();
        initializeConversation();
        refreshStatus();
        if (getServerUrl().isEmpty()) {
            appendMessage("БОГДАН", "Приложение установлено. Открой «Настройки сервера», укажи адрес своего Worker и токен доступа. API-ключ OpenAI в APK не вводится.");
        }
    }

    private void initializeConversation() {
        try {
            conversation.put(new JSONObject()
                    .put("role", "developer")
                    .put("content", "Ты — Bohdan Bridge, помощник для управления собственным Android-планшетом его владельцем. Отвечай на русском. Используй инструменты только для ясных, ограниченных действий на устройстве. Не пытайся обходить разрешения, скрывать работу, получать пароли, читать личные сообщения, включать микрофон/камеру, удалять данные или отключать защиту. Перед любым действием, меняющим экран или вводящим текст, приложение покажет владельцу подтверждение. Не утверждай, что команда выполнена, пока не получишь результат инструмента. Для запуска приложения используй его видимое название. Для нажатия используй точный видимый текст. Если нужный элемент не виден — попроси владельца открыть нужный экран."));
        } catch (JSONException ignored) { }
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(12), dp(16), dp(12));
        root.setBackgroundColor(BG);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);

        TextView title = new TextView(this);
        title.setText("BOHDAN BRIDGE");
        title.setTextColor(RED);
        title.setTextSize(22);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        header.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("Локальное управление Android с подтверждением владельца");
        subtitle.setTextColor(MUTED);
        subtitle.setTextSize(12);
        header.addView(subtitle);

        statusView = new TextView(this);
        statusView.setTextColor(WHITE);
        statusView.setTextSize(12);
        statusView.setPadding(0, dp(8), 0, dp(8));
        header.addView(statusView);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        Button settingsButton = button("Сервер");
        settingsButton.setOnClickListener(v -> showSettings());
        Button accessButton = button("Разрешить управление");
        accessButton.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        actions.addView(settingsButton, new LinearLayout.LayoutParams(0, dp(44), 1));
        actions.addView(accessButton, new LinearLayout.LayoutParams(0, dp(44), 1));
        header.addView(actions);
        root.addView(header);

        chatScroll = new ScrollView(this);
        chatScroll.setFillViewport(true);
        chatColumn = new LinearLayout(this);
        chatColumn.setOrientation(LinearLayout.VERTICAL);
        chatColumn.setPadding(0, dp(12), 0, dp(12));
        chatScroll.addView(chatColumn);
        LinearLayout.LayoutParams scrollParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        scrollParams.topMargin = dp(10);
        scrollParams.bottomMargin = dp(10);
        root.addView(chatScroll, scrollParams);

        LinearLayout composer = new LinearLayout(this);
        composer.setOrientation(LinearLayout.HORIZONTAL);
        messageInput = new EditText(this);
        messageInput.setTextColor(WHITE);
        messageInput.setHintTextColor(MUTED);
        messageInput.setHint("Напиши команду планшету…");
        messageInput.setTextSize(14);
        messageInput.setPadding(dp(12), dp(8), dp(12), dp(8));
        messageInput.setBackgroundColor(PANEL);
        messageInput.setMinHeight(dp(48));
        messageInput.setImeOptions(EditorInfo.IME_ACTION_SEND);
        messageInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        messageInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND) { sendCurrentMessage(); return true; }
            return false;
        });
        composer.addView(messageInput, new LinearLayout.LayoutParams(0, dp(50), 1f));
        sendButton = button("Отправить");
        sendButton.setOnClickListener(v -> sendCurrentMessage());
        LinearLayout.LayoutParams sendParams = new LinearLayout.LayoutParams(dp(104), dp(50));
        sendParams.leftMargin = dp(8);
        composer.addView(sendButton, sendParams);
        root.addView(composer);
        setContentView(root);
    }

    private Button button(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextColor(WHITE);
        b.setTextSize(11);
        b.setAllCaps(false);
        b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(RED));
        return b;
    }

    private void appendMessage(String who, String text) {
        TextView bubble = new TextView(this);
        bubble.setText(who + "\n" + text);
        bubble.setTextColor(WHITE);
        bubble.setTextSize(14);
        bubble.setPadding(dp(12), dp(10), dp(12), dp(10));
        bubble.setBackgroundColor(PANEL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        chatColumn.addView(bubble, lp);
        chatScroll.post(() -> chatScroll.fullScroll(View.FOCUS_DOWN));
    }

    private void refreshStatus() {
        boolean access = BridgeAccessibilityService.isConnected();
        boolean configured = !getServerUrl().isEmpty() && !getBridgeToken().isEmpty();
        statusView.setText((configured ? "СЕРВЕР: настроен" : "СЕРВЕР: не настроен")
                + "    •    " + (access ? "УПРАВЛЕНИЕ: включено" : "УПРАВЛЕНИЕ: выключено"));
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (statusView != null) refreshStatus();
    }

    private void showSettings() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(8), dp(18), 0);

        EditText server = field("Worker URL, например https://my-bridge.workers.dev");
        server.setText(getServerUrl());
        EditText token = field("Токен BRIDGE_TOKEN");
        token.setText(getBridgeToken());
        token.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        EditText model = field("Модель OpenAI");
        model.setText(getModel());

        box.addView(server);
        box.addView(token);
        box.addView(model);
        new AlertDialog.Builder(this)
                .setTitle("Настройки Bohdan Bridge")
                .setMessage("OpenAI API-ключ хранится на сервере Worker, а не в APK. Здесь указываются только URL Worker и его отдельный токен.")
                .setView(box)
                .setNegativeButton("Закрыть", null)
                .setPositiveButton("Сохранить", (d, w) -> {
                    prefs.edit()
                            .putString("server_url", server.getText().toString().trim())
                            .putString("bridge_token", token.getText().toString().trim())
                            .putString("model", model.getText().toString().trim())
                            .apply();
                    refreshStatus();
                    appendMessage("СИСТЕМА", "Настройки сохранены на этом устройстве.");
                }).show();
    }

    private EditText field(String hint) {
        EditText e = new EditText(this);
        e.setSingleLine(true);
        e.setTextSize(13);
        e.setTextColor(WHITE);
        e.setHintTextColor(MUTED);
        e.setHint(hint);
        return e;
    }

    private String getServerUrl() { return prefs.getString("server_url", "").replaceAll("/+$", ""); }
    private String getBridgeToken() { return prefs.getString("bridge_token", ""); }
    private String getModel() {
        String value = prefs.getString("model", DEFAULT_MODEL);
        return value == null || value.trim().isEmpty() ? DEFAULT_MODEL : value.trim();
    }

    private void sendCurrentMessage() {
        String text = messageInput.getText().toString().trim();
        if (text.isEmpty()) return;
        if (getServerUrl().isEmpty() || getBridgeToken().isEmpty()) {
            appendMessage("СИСТЕМА", "Сначала настрой URL Worker и токен доступа через кнопку «Сервер».");
            return;
        }
        if (!getServerUrl().startsWith("https://")) {
            appendMessage("СИСТЕМА", "Для защиты соединения нужен HTTPS-адрес Worker.");
            return;
        }
        messageInput.setText("");
        appendMessage("ТЫ", text);
        try {
            conversation.put(new JSONObject().put("role", "user").put("content", text));
        } catch (JSONException e) {
            appendMessage("ОШИБКА", "Не удалось подготовить сообщение.");
            return;
        }
        setBusy(true);
        requestModel();
    }

    private void setBusy(boolean busy) {
        sendButton.setEnabled(!busy);
        sendButton.setText(busy ? "…" : "Отправить");
        messageInput.setEnabled(!busy);
    }

    private JSONArray tools() throws JSONException {
        JSONArray tools = new JSONArray();
        tools.put(function("get_device_info", "Получить только модель устройства и версию Android.", new String[]{}));
        tools.put(function("open_app", "Открыть установленное приложение по его видимому названию.", new String[]{"app_name"}));
        tools.put(function("tap_text", "Нажать видимый элемент интерфейса по его тексту. Требует подтверждения владельца.", new String[]{"text"}));
        tools.put(function("type_text", "Ввести указанный текст в текущее активное поле. Требует подтверждения владельца.", new String[]{"text"}));
        tools.put(function("scroll_screen", "Прокрутить текущий экран. direction должен быть down или up. Требует подтверждения.", new String[]{"direction"}));
        tools.put(function("go_home", "Перейти на главный экран Android. Требует подтверждения.", new String[]{}));
        return tools;
    }

    private JSONObject function(String name, String description, String[] required) throws JSONException {
        JSONObject properties = new JSONObject();
        if ("app_name".equals(name)) {
            properties.put("app_name", new JSONObject().put("type", "string").put("description", "Видимое название приложения"));
        } else if ("text".equals(name)) {
            properties.put("text", new JSONObject().put("type", "string"));
        } else if ("direction".equals(name)) {
            properties.put("direction", new JSONObject().put("type", "string").put("enum", new JSONArray().put("up").put("down")));
        }
        JSONArray requiredArray = new JSONArray();
        for (String key : required) requiredArray.put(key);
        JSONObject params = new JSONObject()
                .put("type", "object")
                .put("properties", properties)
                .put("required", requiredArray)
                .put("additionalProperties", false);
        return new JSONObject()
                .put("type", "function")
                .put("name", name)
                .put("description", description)
                .put("strict", true)
                .put("parameters", params);
    }

    private void requestModel() {
        final JSONObject body = new JSONObject();
        try {
            body.put("model", getModel());
            body.put("input", conversation);
            body.put("tools", tools());
            body.put("parallel_tool_calls", false);
            body.put("store", false);
        } catch (JSONException e) {
            setBusy(false);
            appendMessage("ОШИБКА", "Не удалось сформировать запрос.");
            return;
        }

        network.execute(() -> {
            HttpURLConnection connection = null;
            try {
                URL url = new URL(getServerUrl() + "/v1/responses");
                connection = (HttpURLConnection) url.openConnection();
                connection.setRequestMethod("POST");
                connection.setConnectTimeout(15000);
                connection.setReadTimeout(60000);
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                connection.setRequestProperty("Authorization", "Bearer " + getBridgeToken());
                byte[] bytes = body.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
                try (OutputStream out = connection.getOutputStream()) { out.write(bytes); }

                int code = connection.getResponseCode();
                InputStream stream = code >= 200 && code < 300
                        ? connection.getInputStream() : connection.getErrorStream();
                String responseText = readAll(stream);
                if (code < 200 || code >= 300) {
                    runOnUiThread(() -> {
                        setBusy(false);
                        appendMessage("ОШИБКА СЕРВЕРА", "HTTP " + code + ": " + responseText);
                    });
                    return;
                }
                JSONObject response = new JSONObject(responseText);
                runOnUiThread(() -> handleResponse(response));
            } catch (Exception e) {
                runOnUiThread(() -> {
                    setBusy(false);
                    appendMessage("ОШИБКА СВЯЗИ", e.getMessage() == null ? e.toString() : e.getMessage());
                });
            } finally {
                if (connection != null) connection.disconnect();
            }
        });
    }

    private String readAll(InputStream stream) throws Exception {
        if (stream == null) return "";
        StringBuilder b = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, java.nio.charset.StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) b.append(line);
        }
        return b.toString();
    }

    private void handleResponse(JSONObject response) {
        JSONArray output = response.optJSONArray("output");
        if (output == null) {
            setBusy(false);
            appendMessage("БОГДАН", response.optString("output_text", "Модель вернула пустой ответ."));
            return;
        }

        JSONObject functionCall = null;
        for (int i = 0; i < output.length(); i++) {
            JSONObject item = output.optJSONObject(i);
            if (item == null) continue;
            conversation.put(item);
            if ("function_call".equals(item.optString("type"))) functionCall = item;
        }

        String answer = extractText(output);
        if (!answer.isEmpty()) appendMessage("БОГДАН", answer);

        if (functionCall != null) {
            setBusy(false);
            handleFunctionCall(functionCall);
        } else {
            setBusy(false);
            if (answer.isEmpty()) appendMessage("БОГДАН", "Ответ получен, но текстовое сообщение отсутствует.");
        }
    }

    private String extractText(JSONArray output) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < output.length(); i++) {
            JSONObject item = output.optJSONObject(i);
            if (item == null || !"message".equals(item.optString("type"))) continue;
            JSONArray content = item.optJSONArray("content");
            if (content == null) continue;
            for (int j = 0; j < content.length(); j++) {
                JSONObject part = content.optJSONObject(j);
                if (part != null && "output_text".equals(part.optString("type"))) {
                    if (text.length() > 0) text.append("\n");
                    text.append(part.optString("text"));
                }
            }
        }
        return text.toString().trim();
    }

    private void handleFunctionCall(JSONObject call) {
        String name = call.optString("name");
        String callId = call.optString("call_id");
        JSONObject args;
        try { args = new JSONObject(call.optString("arguments", "{}")); }
        catch (JSONException e) { finishTool(callId, "Ошибка: аргументы команды повреждены."); return; }

        if ("get_device_info".equals(name)) {
            finishTool(callId, executeTool(name, args));
            return;
        }

        String description = describeAction(name, args);
        new AlertDialog.Builder(this)
                .setTitle("Разрешить действие на планшете?")
                .setMessage("Команда от ИИ:\n\n" + description + "\n\nДействие не начнётся без твоего подтверждения.")
                .setPositiveButton("Разрешить", (dialog, which) -> finishTool(callId, executeTool(name, args)))
                .setNegativeButton("Отмена", (dialog, which) -> finishTool(callId, "Владелец отменил действие."))
                .setCancelable(false)
                .show();
    }

    private String describeAction(String name, JSONObject args) {
        switch (name) {
            case "open_app": return "Открыть приложение: " + args.optString("app_name");
            case "tap_text": return "Нажать элемент с текстом: «" + args.optString("text") + "»";
            case "type_text": return "Ввести текст: «" + args.optString("text") + "»";
            case "scroll_screen": return "Прокрутить экран: " + args.optString("direction");
            case "go_home": return "Перейти на главный экран.";
            default: return "Неизвестная команда: " + name;
        }
    }

    private String executeTool(String name, JSONObject args) {
        try {
            switch (name) {
                case "get_device_info":
                    return new JSONObject()
                            .put("manufacturer", Build.MANUFACTURER)
                            .put("model", Build.MODEL)
                            .put("android_version", Build.VERSION.RELEASE)
                            .put("sdk", Build.VERSION.SDK_INT).toString();
                case "open_app":
                    return openInstalledApp(args.optString("app_name"));
                case "tap_text":
                    return BridgeAccessibilityService.clickVisibleText(args.optString("text"));
                case "type_text":
                    return BridgeAccessibilityService.enterText(args.optString("text"));
                case "scroll_screen":
                    return BridgeAccessibilityService.scroll(args.optString("direction"));
                case "go_home":
                    return BridgeAccessibilityService.goHome();
                default:
                    return "Команда не поддерживается.";
            }
        } catch (Exception e) {
            return "Ошибка выполнения: " + e.getMessage();
        }
    }

    private String openInstalledApp(String appName) {
        if (appName == null || appName.trim().isEmpty()) return "Не указано название приложения.";
        Intent query = new Intent(Intent.ACTION_MAIN, null);
        query.addCategory(Intent.CATEGORY_LAUNCHER);
        for (ResolveInfo info : getPackageManager().queryIntentActivities(query, 0)) {
            CharSequence label = info.loadLabel(getPackageManager());
            if (label != null && label.toString().toLowerCase(Locale.ROOT).contains(appName.toLowerCase(Locale.ROOT))) {
                Intent launch = getPackageManager().getLaunchIntentForPackage(info.activityInfo.packageName);
                if (launch != null) {
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(launch);
                    return "Открыто приложение: " + label;
                }
            }
        }
        return "Не найдено установленное приложение с названием: " + appName;
    }

    private void finishTool(String callId, String result) {
        try {
            conversation.put(new JSONObject()
                    .put("type", "function_call_output")
                    .put("call_id", callId)
                    .put("output", result));
        } catch (JSONException e) {
            appendMessage("ОШИБКА", "Не удалось сохранить результат команды.");
            setBusy(false);
            return;
        }
        appendMessage("УСТРОЙСТВО", result);
        setBusy(true);
        requestModel();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        network.shutdownNow();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
