package org.example;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import javafx.stage.Stage;

import okhttp3.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.JsonNode;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class SingleFileDeepSeekChatBot extends Application {

    // =============== UI 组件 ===============
    private ListView<ChatMessage> chatListView;
    private TextField inputField;
    private Button sendButton;
    private Label statusLabel;
    private ComboBox<String> modelComboBox;

    // =============== 业务对象 ===============
    private ExecutorService executor = Executors.newCachedThreadPool();
    private Stage primaryStage;
    private final ObjectMapper objectMapper = new ObjectMapper();

    // =============== 模型映射 ===============
    private static final String[][] MODELS = {
            {"deepseek-ai/DeepSeek-V3", "DeepSeek V3"},
            {"deepseek-ai/DeepSeek-Coder-V2", "DeepSeek Coder V2"}
    };

    // =============== 主入口 (已修改，支持系统属性和环境变量) ===============
    public static void main(String[] args) {
        // 【核心修改】读取API密钥的策略：优先系统属性(-D参数)，其次环境变量
        String apiKey = System.getProperty("DEEPSEEK_API_KEY"); // 从Maven插件配置的<option>读取
        if (apiKey == null || apiKey.trim().isEmpty()) {
            apiKey = System.getenv("DEEPSEEK_API_KEY"); // 从操作系统环境变量读取
        }

        // 统一检查密钥是否存在
        if (apiKey == null || apiKey.trim().isEmpty()) {
            System.err.println("==================================================");
            System.err.println("              错误：缺少 API 密钥");
            System.err.println("==================================================");
            System.err.println("[原因] 程序启动需要 DeepSeek API 密钥，但未找到。");
            System.err.println();
            System.err.println("[解决方案] 请选择以下任一方式提供密钥：");
            System.err.println();
            System.err.println("A) 通过 Maven 运行（推荐）：");
            System.err.println("   在 pom.xml 文件的 <options> 配置中设置，例如：");
            System.err.println("   <option>-DDEEPSEEK_API_KEY=sk-你的真实密钥</option>");
            System.err.println();
            System.err.println("B) 通过命令行或脚本运行：");
            System.err.println("   设置系统环境变量 DEEPSEEK_API_KEY。");
            System.err.println("   Windows CMD:   set DEEPSEEK_API_KEY=sk-xxx");
            System.err.println("   Windows PS:    $env:DEEPSEEK_API_KEY=\"sk-xxx\"");
            System.err.println("   Mac/Linux:     export DEEPSEEK_API_KEY=sk-xxx");
            System.err.println();
            System.err.println("C) 在IDEA中直接运行时：");
            System.err.println("   在运行配置(Run Configuration)中添加环境变量。");
            System.err.println();
            System.err.println("获取密钥: https://platform.deepseek.com/api_keys");
            System.err.println("==================================================");
            System.exit(1);
        }

        // 【关键】使用Application.launch启动JavaFX，避免模块化问题
        Application.launch(SingleFileDeepSeekChatBot.class, args);
    }

    @Override
    public void start(Stage stage) {
        primaryStage = stage;
        primaryStage.setTitle("JavaFX DeepSeek 聊天助手");

        // 1. 创建聊天消息列表
        chatListView = new ListView<>();
        chatListView.setCellFactory(param -> new ChatMessageCell());
        chatListView.setItems(FXCollections.observableArrayList());

        // 2. 模型选择下拉框
        modelComboBox = new ComboBox<>();
        for (String[] model : MODELS) {
            modelComboBox.getItems().add(model[1]);
        }
        modelComboBox.setValue(MODELS[0][1]);
        HBox modelBox = new HBox(10, new Label("模型:"), modelComboBox);
        modelBox.setPadding(new Insets(5, 10, 5, 10));

        // 3. 输入区域
        inputField = new TextField();
        inputField.setPromptText("输入消息，按回车发送...");
        inputField.setPrefWidth(400);
        inputField.setOnAction(e -> sendMessage());

        sendButton = new Button("发送");
        sendButton.setOnAction(e -> sendMessage());
        sendButton.setStyle("-fx-background-color: #4CAF50; -fx-text-fill: white;");

        HBox inputBox = new HBox(10, inputField, sendButton);
        inputBox.setPadding(new Insets(10));
        inputBox.setAlignment(Pos.CENTER);

        // 4. 状态栏
        statusLabel = new Label("就绪 | 请开始对话");
        statusLabel.setPadding(new Insets(5, 10, 5, 10));

        // 5. 控制按钮
        Button clearButton = new Button("清空对话");
        clearButton.setOnAction(e -> clearChat());
        Button themeButton = new Button("切换深色主题");
        themeButton.setOnAction(e -> toggleTheme());

        HBox controlBox = new HBox(10, clearButton, themeButton);
        controlBox.setPadding(new Insets(5, 10, 10, 10));
        controlBox.setAlignment(Pos.CENTER_RIGHT);

        // 6. 主布局装配
        VBox mainLayout = new VBox(10);
        mainLayout.setPadding(new Insets(10));
        mainLayout.setStyle("-fx-background-color: #f5f5f5;");

        Label titleLabel = new Label("🤖 DeepSeek JavaFX 聊天助手");
        titleLabel.setStyle("-fx-font-size: 16px; -fx-font-weight: bold;");

        mainLayout.getChildren().addAll(
                titleLabel, modelBox, chatListView, inputBox, controlBox, statusLabel
        );
        VBox.setVgrow(chatListView, Priority.ALWAYS);

        Scene scene = new Scene(mainLayout, 800, 600);
        primaryStage.setScene(scene);
        primaryStage.show();

        // 7. 添加欢迎消息
        addMessageToChat("系统", "欢迎使用！我已接入DeepSeek大模型。\n请在上方选择模型后开始对话。", true, Color.ROYALBLUE);
        inputField.requestFocus();
    }

    // =============== 核心聊天方法 ===============
    private void sendMessage() {
        String userInput = inputField.getText().trim();
        if (userInput.isEmpty()) return;

        addMessageToChat("您", userInput, false, Color.DARKGREEN);
        inputField.clear();
        setUiDisabled(true);
        updateStatus("正在思考...");

        executor.submit(() -> {
            try {
                String selectedDisplayName = modelComboBox.getValue();
                String selectedModelId = MODELS[0][0];
                for (String[] model : MODELS) {
                    if (model[1].equals(selectedDisplayName)) {
                        selectedModelId = model[0];
                        break;
                    }
                }

                String aiResponse = callDeepSeekAPI(userInput, selectedModelId);

                Platform.runLater(() -> {
                    addMessageToChat("DeepSeek", aiResponse, true, Color.PURPLE);
                    setUiDisabled(false);
                    updateStatus("就绪 | 模型: " + selectedDisplayName);
                    inputField.requestFocus();
                });

            } catch (Exception e) {
                Platform.runLater(() -> {
                    String errorMsg = e.getMessage();
                    if (errorMsg.contains("HTTP 401")) {
                        errorMsg = "API密钥无效，请检查DEEPSEEK_API_KEY";
                    } else if (errorMsg.contains("connect") || errorMsg.contains("Connection")) {
                        errorMsg = "网络连接失败，请检查网络";
                    }
                    addMessageToChat("系统", "调用失败: " + errorMsg, true, Color.RED);
                    setUiDisabled(false);
                    updateStatus("错误: " + errorMsg);
                    inputField.requestFocus();
                });
                e.printStackTrace();
            }
        });
    }

    /**
     * 调用DeepSeek API的核心方法 (兼容OpenAI API格式)
     */
    private String callDeepSeekAPI(String userMessage, String modelName) throws Exception {
        // 读取API密钥（与main方法逻辑一致）
        String apiKey = System.getProperty("DEEPSEEK_API_KEY");
        if (apiKey == null || apiKey.trim().isEmpty()) {
            apiKey = System.getenv("DEEPSEEK_API_KEY");
        }
        if (apiKey == null || apiKey.trim().isEmpty()) {
            throw new Exception("未设置API密钥，请通过系统属性或环境变量提供 DEEPSEEK_API_KEY");
        }

        String apiUrl = "https://api.siliconflow.cn/v1/chat/completions";

        Map<String, Object> requestMap = new HashMap<>();
        requestMap.put("model", modelName);

        List<Map<String, String>> messages = new ArrayList<>();
        messages.add(Map.of("role", "system", "content", "你是一个友好的JavaFX应用程序助手，回答简洁明了。"));
        messages.add(Map.of("role", "user", "content", userMessage));

        requestMap.put("messages", messages);
        requestMap.put("temperature", 0.7);
        requestMap.put("stream", false);
        requestMap.put("max_tokens", 2000);

        String requestBody = objectMapper.writeValueAsString(requestMap);

        OkHttpClient client = new OkHttpClient();
        RequestBody body = RequestBody.create(requestBody, MediaType.parse("application/json"));

        Request request = new Request.Builder()
                .url(apiUrl)
                .post(body)
                .addHeader("Content-Type", "application/json")
                .addHeader("Authorization", "Bearer " + apiKey)
                .addHeader("Accept", "application/json")
                .build();

        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                String errorBody = response.body() != null ? response.body().string() : "无响应体";
                throw new Exception("HTTP 请求失败，代码: " + response.code() + "， 信息: " + errorBody);
            }

            String responseBody = response.body().string();
            JsonNode rootNode = objectMapper.readTree(responseBody);

            if (!rootNode.has("choices") || rootNode.path("choices").size() == 0) {
                throw new Exception("API响应格式异常: " + responseBody);
            }

            return rootNode.path("choices").get(0).path("message").path("content").asText();
        }
    }

    // =============== UI辅助方法 ===============
    private void addMessageToChat(String sender, String text, boolean isSystem, Color color) {
        ChatMessage msg = new ChatMessage(sender, text, isSystem, color);
        Platform.runLater(() -> {
            chatListView.getItems().add(msg);
            chatListView.scrollTo(chatListView.getItems().size() - 1);
        });
    }

    private void clearChat() {
        chatListView.getItems().clear();
        addMessageToChat("系统", "对话历史已清空。", true, Color.BLUE);
    }

    private void toggleTheme() {
        Scene scene = primaryStage.getScene();
        if ("dark".equals(scene.getUserData())) {
            scene.setUserData("");
            scene.getStylesheets().clear();
            scene.getRoot().setStyle("-fx-background-color: #f5f5f5;");
            updateStatus("已切换为浅色主题");
        } else {
            scene.setUserData("dark");
            String darkStyle = """
                    .root { -fx-background-color: #2b2b2b; }
                    .label { -fx-text-fill: #e0e0e0; }
                    .text-field, .list-view, .combo-box {
                        -fx-background-color: #3c3c3c;
                        -fx-text-fill: #e0e0e0;
                    }
                    .button {
                        -fx-background-color: #505050;
                        -fx-text-fill: white;
                    }
                    """;
            scene.getStylesheets().add("data:text/css," + darkStyle.replace("\n", " "));
            updateStatus("已切换为深色主题");
        }
    }

    private void setUiDisabled(boolean disabled) {
        Platform.runLater(() -> {
            inputField.setDisable(disabled);
            sendButton.setDisable(disabled);
            sendButton.setText(disabled ? "思考中..." : "发送");
        });
    }

    private void updateStatus(String text) {
        Platform.runLater(() -> statusLabel.setText("状态: " + text));
    }

    @Override
    public void stop() {
        executor.shutdown();
    }

    // =============== 内部类：聊天消息数据模型 ===============
    private static class ChatMessage {
        final String sender;
        final String content;
        final boolean isSystem;
        final Color color;
        final LocalDateTime timestamp;

        ChatMessage(String sender, String content, boolean isSystem, Color color) {
            this.sender = sender;
            this.content = content;
            this.isSystem = isSystem;
            this.color = color;
            this.timestamp = LocalDateTime.now();
        }

        String getFormattedTime() {
            return timestamp.format(DateTimeFormatter.ofPattern("HH:mm:ss"));
        }
    }

    // =============== 内部类：聊天消息单元格渲染器 ===============
    private static class ChatMessageCell extends ListCell<ChatMessage> {
        @Override
        protected void updateItem(ChatMessage item, boolean empty) {
            super.updateItem(item, empty);
            if (empty || item == null) {
                setText(null);
                setGraphic(null);
            } else {
                VBox bubble = new VBox(5);
                bubble.setPadding(new Insets(8));
                bubble.setMaxWidth(500);

                Label senderLabel = new Label(item.sender + "  [" + item.getFormattedTime() + "]");
                senderLabel.setTextFill(item.color);
                senderLabel.setFont(Font.font("Microsoft YaHei", 12));

                TextFlow contentFlow = new TextFlow();
                Text contentText = new Text(item.content);
                contentText.setWrappingWidth(480);
                contentText.setFont(Font.font("Microsoft YaHei", 14));
                contentFlow.getChildren().add(contentText);

                String bgColor = item.sender.equals("您") ? "#E3F2FD" :
                        item.isSystem ? "#FFF3E0" : "#F5F5F5";
                bubble.setStyle("-fx-background-color: " + bgColor + "; -fx-background-radius: 8;");
                bubble.getChildren().addAll(senderLabel, contentFlow);

                HBox cellBox = new HBox();
                if (item.sender.equals("您")) {
                    cellBox.getChildren().add(bubble);
                    cellBox.setAlignment(Pos.CENTER_RIGHT);
                } else {
                    cellBox.getChildren().add(bubble);
                }
                cellBox.setPadding(new Insets(2, 5, 2, 5));
                setGraphic(cellBox);
            }
        }
    }
}