import org.json.JSONArray;
import org.json.JSONObject;

import javax.swing.*;
import java.awt.*;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.List;

public class ADBChecker extends JFrame {
    private JTextArea logArea;
    private JButton startButton, stopButton, restartADBButton, startAppiumButton, stopAppiumButton, restartAppiumButton;
    private JTextField adbPathField, appiumPathField, appiumFarmUrlField, targetDeviceField, telegramTokenField, telegramChatIdField;
    private JTextField confirmationDelayField, checkIntervalField, appiumCommandField, appiumPortField, nodeNameField, nodeNumberField, androidSdkPathField;
    private JTextField udidField, snField, idField, ipField, udidAllField, snAllField, idAllField, ipAllField;
    private JButton addDeviceButton, addAllDeviceButton, viewAllDevicesButton;
    private JList<String> expectedDeviceList, allDeviceList;
    private DefaultListModel<String> expectedDeviceModel, allDeviceModel;
    private volatile boolean isRunning = false;
    private volatile boolean hasIssues = false;
    private Thread monitorThread;
    private Map<String, Device> expectedDevices = new HashMap<>();
    private Map<String, Device> allDevices = new HashMap<>();
    private Set<String> currentDevices = new HashSet<>();
    private Set<String> notifiedMissingDevices = new HashSet<>();
    private static final String CONFIG_FILE = "config.json";
    private boolean adbRestartedRecently = false;
    private volatile boolean isAppiumRunning = false;
    private Process appiumProcess;
    private Process appiumCmdProcess;
    private boolean isEditingExpected = false;
    private String editingUdid = null;
    private String currentCmdTitle = null;
    private Integer currentCmdPid = null;
    private int lastUpdateId = 0;
    private static final String EMOJI_PROCESS = "\u23F3";
    private static final String EMOJI_SUCCESS = "\u2705";
    private static final String EMOJI_FAILED = "\u274C";

    private static class Device {
        String udid, sn, id, ip;

        Device(String udid, String sn, String id, String ip) {
            this.udid = udid;
            this.sn = sn;
            this.id = id;
            this.ip = ip;
        }

        @Override
        public String toString() {
            return udid + " " + sn + " " + id + " " + ip;
        }

        String toTelegramFormat() {
            return udid + " " + sn + " " + id + " " + ip;
        }
    }

    public ADBChecker() {
        setTitle("ADBChecker");
        setSize(700, 400);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLayout(new BorderLayout());

        UIManager.put("control", new Color(40, 44, 52));
        UIManager.put("text", new Color(220, 220, 220));
        UIManager.put("nimbusBase", new Color(25, 30, 35));
        UIManager.put("nimbusFocus", new Color(80, 90, 100));
        UIManager.put("ScrollBar.thumb", new Color(60, 70, 80));
        UIManager.put("ScrollBar.track", new Color(30, 35, 40));
        try {
            UIManager.setLookAndFeel("javax.swing.plaf.nimbus.NimbusLookAndFeel");
        } catch (Exception e) {
            e.printStackTrace();
        }

        JTabbedPane tabbedPane = new JTabbedPane();
        tabbedPane.setBackground(new Color(40, 44, 52));
        tabbedPane.setForeground(new Color(220, 220, 220));

        JPanel devicesPanel = new JPanel(new GridBagLayout());
        devicesPanel.setBackground(new Color(40, 44, 52));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.anchor = GridBagConstraints.NORTHWEST;

        JPanel buttonPanel = new JPanel(new GridLayout(2, 3, 10, 5));
        buttonPanel.setBackground(new Color(40, 44, 52));
        buttonPanel.setMaximumSize(new Dimension(450, 60));

        startButton = new JButton("Start Monitoring");
        stopButton = new JButton("Stop Monitoring");
        stopButton.setEnabled(false);
        restartADBButton = new JButton("Restart ADB");
        startAppiumButton = new JButton("Start Appium");
        stopAppiumButton = new JButton("Stop Appium");
        stopAppiumButton.setEnabled(false);
        restartAppiumButton = new JButton("Restart Appium");
        restartAppiumButton.setEnabled(false);

        buttonPanel.add(startButton);
        buttonPanel.add(stopButton);
        buttonPanel.add(restartADBButton);
        buttonPanel.add(startAppiumButton);
        buttonPanel.add(stopAppiumButton);
        buttonPanel.add(restartAppiumButton);

        gbc.gridx = 0;
        gbc.gridy = 0;
        devicesPanel.add(buttonPanel, gbc);

        gbc.gridy = 1;
        devicesPanel.add(Box.createVerticalStrut(10), gbc);

        JPanel inputPanel = new JPanel(new GridBagLayout());
        inputPanel.setBackground(new Color(40, 44, 52));
        inputPanel.setMaximumSize(new Dimension(450, 150));
        GridBagConstraints inputGbc = new GridBagConstraints();
        inputGbc.insets = new Insets(3, 2, 3, 2);
        inputGbc.fill = GridBagConstraints.HORIZONTAL;

        udidField = new JTextField(20);
        udidField.setBackground(new Color(60, 70, 80));
        udidField.setForeground(new Color(220, 220, 220));
        JLabel udidLabel = new JLabel("UDID:");
        udidLabel.setForeground(new Color(220, 220, 220));
        inputGbc.gridx = 0;
        inputGbc.gridy = 0;
        inputPanel.add(udidLabel, inputGbc);
        inputGbc.gridx = 1;
        inputPanel.add(udidField, inputGbc);

        snField = new JTextField(20);
        snField.setBackground(new Color(60, 70, 80));
        snField.setForeground(new Color(220, 220, 220));
        JLabel snLabel = new JLabel("SN:");
        snLabel.setForeground(new Color(220, 220, 220));
        inputGbc.gridx = 0;
        inputGbc.gridy = 1;
        inputPanel.add(snLabel, inputGbc);
        inputGbc.gridx = 1;
        inputPanel.add(snField, inputGbc);

        idField = new JTextField(20);
        idField.setBackground(new Color(60, 70, 80));
        idField.setForeground(new Color(220, 220, 220));
        JLabel idLabel = new JLabel("ID:");
        idLabel.setForeground(new Color(220, 220, 220));
        inputGbc.gridx = 0;
        inputGbc.gridy = 2;
        inputPanel.add(idLabel, inputGbc);
        inputGbc.gridx = 1;
        inputPanel.add(idField, inputGbc);

        ipField = new JTextField(20);
        ipField.setBackground(new Color(60, 70, 80));
        ipField.setForeground(new Color(220, 220, 220));
        JLabel ipLabel = new JLabel("IP:");
        ipLabel.setForeground(new Color(220, 220, 220));
        inputGbc.gridx = 0;
        inputGbc.gridy = 3;
        inputPanel.add(ipLabel, inputGbc);
        inputGbc.gridx = 1;
        inputPanel.add(ipField, inputGbc);

        addDeviceButton = new JButton("Add");
        addDeviceButton.setEnabled(false);
        inputGbc.gridx = 1;
        inputGbc.gridy = 4;
        inputGbc.fill = GridBagConstraints.NONE;
        inputPanel.add(addDeviceButton, inputGbc);

        gbc.gridy = 2;
        devicesPanel.add(inputPanel, gbc);

        expectedDeviceModel = new DefaultListModel<>();
        expectedDeviceList = new JList<>(expectedDeviceModel);
        expectedDeviceList.setBackground(new Color(60, 70, 80));
        expectedDeviceList.setForeground(new Color(220, 220, 220));
        JScrollPane listScrollPane = new JScrollPane(expectedDeviceList);
        JLabel devicesLabel = new JLabel("Expected Devices:");
        devicesLabel.setForeground(new Color(220, 220, 220));
        gbc.gridy = 3;
        devicesPanel.add(devicesLabel, gbc);
        gbc.gridy = 4;
        gbc.weighty = 1;
        gbc.fill = GridBagConstraints.BOTH;
        devicesPanel.add(listScrollPane, gbc);

        JPanel deviceButtonPanel = new JPanel(new GridLayout(3, 2, 5, 5));
        deviceButtonPanel.setBackground(new Color(40, 44, 52));

        JButton removeDeviceButton    = new JButton("Remove Selected");
        JButton editDeviceButton      = new JButton("Edit Selected");
        JButton importExpectedButton  = new JButton("Import Expected");
        JButton exportExpectedButton  = new JButton("Export Expected");
        JButton clearExpectedButton   = new JButton("Clear Expected");

        deviceButtonPanel.add(removeDeviceButton);
        deviceButtonPanel.add(editDeviceButton);
        deviceButtonPanel.add(importExpectedButton);
        deviceButtonPanel.add(exportExpectedButton);
        deviceButtonPanel.add(clearExpectedButton);

        removeDeviceButton.addActionListener(e -> removeDevice());

        editDeviceButton.addActionListener(e -> {
            String selected = expectedDeviceList.getSelectedValue();
            if (selected != null) {
                String udid = selected.split(" ")[0];
                Device device = expectedDevices.get(udid);
                if (device != null) {
                    udidField.setText(device.udid);
                    snField.setText(device.sn);
                    idField.setText(device.id);
                    ipField.setText(device.ip);
                    expectedDevices.remove(udid);
                    expectedDeviceModel.removeElement(selected);
                    isEditingExpected = true;
                    editingUdid = udid;
                    addDeviceButton.setText("Save");
                    addDeviceButton.setEnabled(true);
                }
            }
        });


        importExpectedButton.addActionListener(e -> importExpectedDevicesFromCSV());
        exportExpectedButton.addActionListener(e -> exportExpectedDevicesToCSV());
        clearExpectedButton.addActionListener(e -> {
            if (JOptionPane.showConfirmDialog(this,
                    "Are you sure you want to clear all expected devices?",
                    "Confirm Clear",
                    JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) {
                expectedDevices.clear();
                expectedDeviceModel.clear();
                saveConfig();
                log("All expected devices cleared.");
            }
        });

        gbc.gridy = 5;
        gbc.weighty = 0;
        gbc.fill = GridBagConstraints.NONE;
        gbc.anchor = GridBagConstraints.CENTER;
        devicesPanel.add(deviceButtonPanel, gbc);



        tabbedPane.addTab("Devices", devicesPanel);

        JPanel settingsPanel = new JPanel(new GridBagLayout());
        settingsPanel.setBackground(new Color(40, 44, 52));
        GridBagConstraints settingsGbc = new GridBagConstraints();
        settingsGbc.insets = new Insets(5, 5, 5, 5);
        settingsGbc.fill = GridBagConstraints.HORIZONTAL;

        adbPathField = new JTextField(20);
        adbPathField.setBackground(new Color(60, 70, 80));
        adbPathField.setForeground(new Color(220, 220, 220));
        settingsGbc.gridx = 0;
        settingsGbc.gridy = 0;
        settingsPanel.add(new JLabel("ADB Path (optional):") {{ setForeground(new Color(220, 220, 220)); }}, settingsGbc);
        settingsGbc.gridy = 1;
        settingsPanel.add(adbPathField, settingsGbc);

        appiumPathField = new JTextField(20);
        appiumPathField.setBackground(new Color(60, 70, 80));
        appiumPathField.setForeground(new Color(220, 220, 220));
        settingsGbc.gridy = 2;
        settingsPanel.add(new JLabel("Appium Path (e.g., C:\\...\\main.js):") {{ setForeground(new Color(220, 220, 220)); }}, settingsGbc);
        settingsGbc.gridy = 3;
        settingsPanel.add(appiumPathField, settingsGbc);

        androidSdkPathField = new JTextField(20);
        androidSdkPathField.setBackground(new Color(60, 70, 80));
        androidSdkPathField.setForeground(new Color(220, 220, 220));
        settingsGbc.gridy = 4;
        settingsPanel.add(new JLabel("Android SDK Path (optional):") {{ setForeground(new Color(220, 220, 220)); }}, settingsGbc);
        settingsGbc.gridy = 5;
        settingsPanel.add(androidSdkPathField, settingsGbc);

        appiumFarmUrlField = new JTextField(20);
        appiumFarmUrlField.setBackground(new Color(60, 70, 80));
        appiumFarmUrlField.setForeground(new Color(220, 220, 220));
        settingsGbc.gridy = 6;
        settingsPanel.add(new JLabel("Appium Farm URL (optional):") {{ setForeground(new Color(220, 220, 220)); }}, settingsGbc);
        settingsGbc.gridy = 7;
        settingsPanel.add(appiumFarmUrlField, settingsGbc);

        targetDeviceField = new JTextField(20);
        targetDeviceField.setBackground(new Color(60, 70, 80));
        targetDeviceField.setForeground(new Color(220, 220, 220));
        settingsGbc.gridy = 8;
        settingsPanel.add(new JLabel("Target Device (optional):") {{ setForeground(new Color(220, 220, 220)); }}, settingsGbc);
        settingsGbc.gridy = 9;
        settingsPanel.add(targetDeviceField, settingsGbc);

        telegramTokenField = new JTextField(20);
        telegramTokenField.setBackground(new Color(60, 70, 80));
        telegramTokenField.setForeground(new Color(220, 220, 220));
        settingsGbc.gridy = 10;
        settingsPanel.add(new JLabel("Telegram Bot Token:") {{ setForeground(new Color(220, 220, 220)); }}, settingsGbc);
        settingsGbc.gridy = 11;
        settingsPanel.add(telegramTokenField, settingsGbc);

        telegramChatIdField = new JTextField(20);
        telegramChatIdField.setBackground(new Color(60, 70, 80));
        telegramChatIdField.setForeground(new Color(220, 220, 220));
        settingsGbc.gridy = 12;
        settingsPanel.add(new JLabel("Telegram Channel ID:") {{ setForeground(new Color(220, 220, 220)); }}, settingsGbc);
        settingsGbc.gridy = 13;
        settingsPanel.add(telegramChatIdField, settingsGbc);

        confirmationDelayField = new JTextField(5);
        confirmationDelayField.setBackground(new Color(60, 70, 80));
        confirmationDelayField.setForeground(new Color(220, 220, 220));
        confirmationDelayField.setText("5");
        settingsGbc.gridy = 14;
        settingsPanel.add(new JLabel("Confirmation Delay (min):") {{ setForeground(new Color(220, 220, 220)); }}, settingsGbc);
        settingsGbc.gridy = 15;
        settingsPanel.add(confirmationDelayField, settingsGbc);

        checkIntervalField = new JTextField(5);
        checkIntervalField.setBackground(new Color(60, 70, 80));
        checkIntervalField.setForeground(new Color(220, 220, 220));
        checkIntervalField.setText("1");
        settingsGbc.gridy = 16;
        settingsPanel.add(new JLabel("Check Interval (min):") {{ setForeground(new Color(220, 220, 220)); }}, settingsGbc);
        settingsGbc.gridy = 17;
        settingsPanel.add(checkIntervalField, settingsGbc);

        appiumCommandField = new JTextField(20);
        appiumCommandField.setBackground(new Color(60, 70, 80));
        appiumCommandField.setForeground(new Color(220, 220, 220));
        appiumCommandField.setText("server -ka 800 --use-plugins device-farm --config C:/Users/User/Desktop/hub/hub-config.json -pa /wd/hub --plugin-device-farm-platform=android --plugin-device-farm-max-sessions=64 --allow-cors --relaxed-security");
        settingsGbc.gridy = 18;
        settingsPanel.add(new JLabel("Appium Start Command:") {{ setForeground(new Color(220, 220, 220)); }}, settingsGbc);
        settingsGbc.gridy = 19;
        settingsPanel.add(appiumCommandField, settingsGbc);

        appiumPortField = new JTextField(5);
        appiumPortField.setBackground(new Color(60, 70, 80));
        appiumPortField.setForeground(new Color(220, 220, 220));
        appiumPortField.setText("4723");
        settingsGbc.gridy = 20;
        settingsPanel.add(new JLabel("Appium Port:") {{ setForeground(new Color(220, 220, 220)); }}, settingsGbc);
        settingsGbc.gridy = 21;
        settingsPanel.add(appiumPortField, settingsGbc);

        nodeNameField = new JTextField(20);
        nodeNameField.setBackground(new Color(60, 70, 80));
        nodeNameField.setForeground(new Color(220, 220, 220));
        nodeNameField.setText("NODE 1");
        settingsGbc.gridy = 22;
        settingsPanel.add(new JLabel("Node Name:") {{ setForeground(new Color(220, 220, 220)); }}, settingsGbc);
        settingsGbc.gridy = 23;
        settingsPanel.add(nodeNameField, settingsGbc);

        nodeNumberField = new JTextField(5);
        nodeNumberField.setBackground(new Color(60, 70, 80));
        nodeNumberField.setForeground(new Color(220, 220, 220));
        nodeNumberField.setText("1");
        settingsGbc.gridy = 24;
        settingsPanel.add(new JLabel("Node Number (0-4):") {{ setForeground(new Color(220, 220, 220)); }}, settingsGbc);
        settingsGbc.gridy = 25;
        settingsPanel.add(nodeNumberField, settingsGbc);

        viewAllDevicesButton = new JButton("View/Edit All Devices");
        settingsGbc.gridy = 26;
        settingsGbc.fill = GridBagConstraints.NONE;
        settingsPanel.add(viewAllDevicesButton, settingsGbc);

        tabbedPane.addTab("Settings", new JScrollPane(settingsPanel));

        logArea = new JTextArea(5, 20);
        logArea.setEditable(false);
        logArea.setBackground(new Color(25, 30, 35));
        logArea.setForeground(new Color(220, 220, 220));
        JScrollPane logScrollPane = new JScrollPane(logArea);

        JSplitPane splitPane = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, tabbedPane, logScrollPane);
        splitPane.setDividerLocation(450);
        splitPane.setResizeWeight(0.7);
        add(splitPane, BorderLayout.CENTER);

        startButton.addActionListener(e -> startMonitoring());
        stopButton.addActionListener(e -> stopMonitoring());
        addDeviceButton.addActionListener(e -> addDevice());
        removeDeviceButton.addActionListener(e -> removeDevice());
        startAppiumButton.addActionListener(e -> startAppiumServer());
        stopAppiumButton.addActionListener(e -> stopAppiumServer());
        restartAppiumButton.addActionListener(e -> restartAppiumServer());
        restartADBButton.addActionListener(e -> restartADBServerManually());
        viewAllDevicesButton.addActionListener(e -> showAllDevicesWindow());

        udidField.addKeyListener(new java.awt.event.KeyAdapter() {
            public void keyReleased(java.awt.event.KeyEvent evt) { checkInputFields(); }
        });
        snField.addKeyListener(new java.awt.event.KeyAdapter() {
            public void keyReleased(java.awt.event.KeyEvent evt) { checkInputFields(); }
        });
        idField.addKeyListener(new java.awt.event.KeyAdapter() {
            public void keyReleased(java.awt.event.KeyEvent evt) { checkInputFields(); }
        });
        ipField.addKeyListener(new java.awt.event.KeyAdapter() {
            public void keyReleased(java.awt.event.KeyEvent evt) { checkInputFields(); }
        });

        loadConfig();
        startMonitoring();
    }

    private void checkInputFields() {
        addDeviceButton.setEnabled(!udidField.getText().trim().isEmpty() &&
                !snField.getText().trim().isEmpty() &&
                !idField.getText().trim().isEmpty() &&
                !ipField.getText().trim().isEmpty());
    }

    private int sendTelegramMessageWithId(String telegramToken, String chatId, String message) {
        try {
            String encodedMessage = URLEncoder.encode(message, "UTF-8");
            String urlString = "https://api.telegram.org/bot" + telegramToken + "/sendMessage?chat_id=" +
                    chatId + "&text=" + encodedMessage;
            URL url = new URL(urlString);
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(5000);
            int responseCode = conn.getResponseCode();
            if (responseCode == 200) {
                StringBuilder response = new StringBuilder();
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream()))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        response.append(line);
                    }
                }
                JSONObject json = new JSONObject(response.toString());
                if (json.getBoolean("ok")) {
                    return json.getJSONObject("result").getInt("message_id");
                }
                log("Telegram API response not OK: " + json.toString());
            } else {
                log("Telegram API error: HTTP " + responseCode);
            }
            conn.disconnect();
        } catch (Exception e) {
            log("Error sending Telegram message with ID: " + e.getMessage());
        }
        return -1;
    }

    private boolean editTelegramMessage(String telegramToken, String chatId, int messageId, String newMessage) {
        try {
            String encodedMessage = URLEncoder.encode(newMessage, "UTF-8");
            String urlString = "https://api.telegram.org/bot" + telegramToken + "/editMessageText?chat_id=" +
                    chatId + "&message_id=" + messageId + "&text=" + encodedMessage;
            URL url = new URL(urlString);
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(5000);
            int responseCode = conn.getResponseCode();
            if (responseCode == 200) {
                log("Telegram message edited: " + newMessage.split("\n")[0]);
                return true;
            } else {
                log("Telegram API error editing message: HTTP " + responseCode);
            }
            conn.disconnect();
        } catch (Exception e) {
            log("Error editing Telegram message: " + e.getMessage());
        }
        return false;
    }

    private void startMonitoring() {
        if (!isRunning) {
            isRunning = true;
            startButton.setEnabled(false);
            stopButton.setEnabled(true);
            saveConfig();
            log("Monitoring started...");

            monitorThread = new Thread(this::monitorTelegram);
            monitorThread.start();

            new Thread(this::monitorDevices).start();
        }
    }

    private void stopMonitoring() {
        if (isRunning) {
            isRunning = false;
            startButton.setEnabled(true);
            stopButton.setEnabled(false);
            if (monitorThread != null) {
                monitorThread.interrupt();
            }
            saveConfig();
            log("Monitoring stopped.");
        }
    }

    private void monitorTelegram() {
        while (isRunning) {
            try {
                String telegramToken = telegramTokenField.getText().trim();
                String chatId = telegramChatIdField.getText().trim();
                String nodeNumber = nodeNumberField.getText().trim();
                if (telegramToken.isEmpty() || chatId.isEmpty()) {
                    log("Telegram token or chat ID missing, skipping Telegram monitoring.");
                    Thread.sleep(5000);
                    continue;
                }

                log("Requesting updates for bot on node " + nodeNumber + " with offset " + (lastUpdateId + 1));
                String updates = getTelegramUpdates(telegramToken, String.valueOf(lastUpdateId + 1));
                log("Received updates: " + updates);

                JSONObject json = new JSONObject(updates);
                if (!json.getBoolean("ok")) {
                    log("Telegram API response not OK: " + json.toString());
                    Thread.sleep(5000);
                    continue;
                }

                JSONArray result = json.getJSONArray("result");
                if (result.length() == 0) {
                    log("No new updates for node " + nodeNumber);
                }

                for (int i = 0; i < result.length(); i++) {
                    JSONObject update = result.getJSONObject(i);
                    int updateId = update.getInt("update_id");
                    if (updateId > lastUpdateId) {
                        lastUpdateId = updateId;
                        saveConfig();
                        if (update.has("channel_post")) {
                            JSONObject channelPost = update.getJSONObject("channel_post");
                            if (!channelPost.has("text")) {
                                log("Received channel post without text, skipping: " + channelPost.toString());
                                continue;
                            }
                            String receivedChatId = String.valueOf(channelPost.getJSONObject("chat").getLong("id"));
                            String messageText = channelPost.getString("text").trim();
                            log("Channel post received from chat " + receivedChatId + ": " + messageText);
                            if (receivedChatId.equals(chatId)) {
                                processTelegramCommand(messageText, nodeNumber, telegramToken, chatId);
                            } else {
                                log("Received chat_id " + receivedChatId + " does not match expected " + chatId);
                            }
                        } else {
                            log("Update is not a channel post: " + update.toString());
                        }
                    } else {
                        log("Skipping old update with ID " + updateId + " (lastUpdateId = " + lastUpdateId + ")");
                    }
                }
                Thread.sleep(1000);
            } catch (Exception e) {
                log("Error in Telegram monitoring: " + e.getMessage());
                try {
                    Thread.sleep(5000);
                } catch (InterruptedException ie) {
                    break;
                }
            }
        }
        saveConfig();
    }

    private void monitorDevices() {
        while (isRunning) {
            try {
                String targetDevice = targetDeviceField.getText().trim();
                long confirmationDelay = parseTimerField(confirmationDelayField, 5) * 60000L;
                long checkInterval = parseTimerField(checkIntervalField, 1) * 60000L;

                if (!targetDevice.isEmpty()) {
                    Set<String> newDevices = getConnectedDevices();
                    boolean targetDetected = newDevices.contains(targetDevice) && !currentDevices.contains(targetDevice);
                    if (targetDetected) {
                        log("Target " + targetDevice + " detected.");
                        hasIssues = true;
                    }

                    if (hasIssues) {
                        log("Waiting " + (confirmationDelay / 60000) + " minutes to confirm target issue...");
                        Thread.sleep(confirmationDelay);

                        Set<String> confirmedDevices = getConnectedDevices();
                        if (confirmedDevices.contains(targetDevice)) {
                            log("Target " + targetDevice + " still present. Restarting ADB and Appium...");
                            String appiumFarmUrl = appiumFarmUrlField.getText().trim();
                            if (!appiumFarmUrl.isEmpty() && waitForAppiumFarmFree(appiumFarmUrl)) {
                                boolean adbSuccess = restartADBServer();
                                Thread.sleep(3000);
                                boolean appiumSuccess = isAppiumRunning && restartAppiumServer();

                                StringBuilder telegramMessage = new StringBuilder("#FarmRefresh\n");
                                telegramMessage.append(nodeNameField.getText().trim()).append("\n");
                                telegramMessage.append("ADB restarted: ").append(adbSuccess ? "SUCCESS" : "FAILED").append("\n");
                                telegramMessage.append("APPIUM restarted: ").append(appiumSuccess ? "SUCCESS" : "FAILED");
                                if (!telegramTokenField.getText().trim().isEmpty() && !telegramChatIdField.getText().trim().isEmpty()) {
                                    sendTelegramMessage(telegramTokenField.getText().trim(), telegramChatIdField.getText().trim(), telegramMessage.toString());
                                }
                                adbRestartedRecently = true;
                            } else {
                                log("Restart aborted due to farm issues or missing URL.");
                            }
                        } else {
                            log("Target " + targetDevice + " disappeared after delay.");
                        }
                        hasIssues = false;
                    }
                    currentDevices = new HashSet<>(newDevices);
                }
                Thread.sleep(checkInterval);
            } catch (InterruptedException e) {
                break;
            } catch (Exception e) {
                log("Error in device monitoring: " + e.getMessage());
            }
        }
    }

    private String getTelegramUpdates(String telegramToken, String offset) throws IOException {
        String urlString = "https://api.telegram.org/bot" + telegramToken + "/getUpdates?timeout=60";
        if (offset != null && !offset.isEmpty()) {
            urlString += "&offset=" + offset;
        }
        URL url = new URL(urlString);
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod("GET");
        conn.setConnectTimeout(65000);
        conn.setReadTimeout(65000);

        StringBuilder response = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"))) {
            String line;
            while ((line = reader.readLine()) != null) {
                response.append(line);
            }
        } catch (IOException e) {
            StringBuilder errorResponse = new StringBuilder();
            try (BufferedReader errorReader = new BufferedReader(new InputStreamReader(conn.getErrorStream(), "UTF-8"))) {
                String errorLine;
                while ((errorLine = errorReader.readLine()) != null) {
                    errorResponse.append(errorLine);
                }
                log("Telegram API error response: " + errorResponse.toString());
            }
            throw new IOException("Failed to get Telegram updates: " + e.getMessage() + ", response: " + errorResponse.toString());
        } finally {
            conn.disconnect();
        }
        return response.toString();
    }

    private void processTelegramCommand(String command, String nodeNumber, String telegramToken, String chatId) throws IOException {
        String[] validCommands = {
                "/restartadball", "/restartadb0", "/restartadb1", "/restartadb2", "/restartadb3", "/restartadb4",
                "/restartappiumall", "/restartappium0", "/restartappium1", "/restartappium2", "/restartappium3", "/restartappium4",
                "/startappiumall", "/startappium0", "/startappium1", "/startappium2", "/startappium3", "/startappium4",
                "/stopappiumall", "/stopappium0", "/stopappium1", "/stopappium2", "/stopappium3", "/stopappium4",
                "/rebootdevicesall", "/rebootdevices0", "/rebootdevices1", "/rebootdevices2", "/rebootdevices3", "/rebootdevices4",
                "/statusadb", "/statusappium", "/rebootdevices", "/help", "/logs"
        };
        command = command.trim();
        String[] commandParts = command.split("\\s+", 2);
        String commandPrefix = commandParts[0].toLowerCase().replace("#", "/");

        if (Arrays.stream(validCommands).noneMatch(commandPrefix::equals)) {
            log("Unknown command received: " + commandPrefix);
            return;
        }

        boolean isAll = commandPrefix.endsWith("all");
        boolean isForThisNode = commandPrefix.endsWith(nodeNumber) || isAll ||
                commandPrefix.equals("/rebootdevices") ||
                commandPrefix.equals("/logs") ||
                (commandPrefix.equals("/help") && nodeNumber.equals("0")) ||
                commandPrefix.equals("/statusadb") ||
                (commandPrefix.equals("/statusappium") && nodeNumber.equals("0")) ||
                commandPrefix.equals("/restartadb");

        if (!isForThisNode) {
            log("Command " + commandPrefix + " not for this node (" + nodeNumber + "), skipping.");
            return;
        }

        log("Processing command: " + commandPrefix);

        if (commandPrefix.startsWith("/restartadb")) {
            if (!isRunningAsAdmin()) {
                log("Command " + commandPrefix + " requires administrator privileges.");
                sendTelegramMessage(telegramToken, chatId, nodeNameField.getText().trim() + "\nCommand: " + commandPrefix + "\n" + EMOJI_FAILED + " ADB restart: FAILED (not running as administrator)");
                return;
            }
            String initialMessage = nodeNameField.getText().trim() + "\nCommand: " + commandPrefix + "\nADB restart: PROCESS " + EMOJI_PROCESS;
            int messageId = sendTelegramMessageWithId(telegramToken, chatId, initialMessage);
            boolean success = restartADBServer();
            if (messageId != -1) {
                Set<String> devices = getConnectedDevices();
                String finalMessage = nodeNameField.getText().trim() + "\nCommand: " + commandPrefix + "\nADB restart: " +
                        (success ? "SUCCESS " + EMOJI_SUCCESS : "FAILED " + EMOJI_FAILED) +
                        "\nCount devices: " + devices.size() + "\nConnected devices: " + String.join(", ", devices);
                editTelegramMessage(telegramToken, chatId, messageId, finalMessage);
            } else {
                sendTelegramMessage(telegramToken, chatId, nodeNameField.getText().trim() + "\nCommand: " + commandPrefix + "\nADB restart: " +
                        (success ? "SUCCESS " + EMOJI_SUCCESS : "FAILED " + EMOJI_FAILED));
            }
        } else if (commandPrefix.startsWith("/restartappium")) {
            int port = parseAppiumPort();
            if (!isPortAvailable(port)) {
                log("Port " + port + " is occupied, cannot restart Appium.");
                sendTelegramMessage(telegramToken, chatId, nodeNameField.getText().trim() + "\nCommand: " + commandPrefix + "\n" + EMOJI_FAILED + " Appium restart: FAILED (port " + port + " occupied)");
                return;
            }
            String initialMessage = nodeNameField.getText().trim() + "\nCommand: " + commandPrefix + "\n" + EMOJI_PROCESS + " Appium restart: PROCESS...";
            int messageId = sendTelegramMessageWithId(telegramToken, chatId, initialMessage);
            boolean success = restartAppiumServer();
            if (messageId != -1) {
                String finalMessage = nodeNameField.getText().trim() + "\nCommand: " + commandPrefix + "\n" +
                        (success ? EMOJI_SUCCESS + " Appium restart: SUCCESS" : EMOJI_FAILED + " Appium restart: FAILED");
                editTelegramMessage(telegramToken, chatId, messageId, finalMessage);
            } else {
                sendTelegramMessage(telegramToken, chatId, nodeNameField.getText().trim() + "\n" +
                        (success ? EMOJI_SUCCESS + " Appium restart: SUCCESS" : EMOJI_FAILED + " Appium restart: FAILED"));
            }
        } else if (commandPrefix.startsWith("/startappium")) {
            int port = parseAppiumPort();
            if (isAppiumRunning(port)) {
                sendTelegramMessage(telegramToken, chatId, nodeNameField.getText().trim() + "\n" + EMOJI_SUCCESS + " Appium already started!");
                log("Appium already running on port " + port + ", skipping start.");
            } else {
                String androidHome = System.getenv("ANDROID_HOME");
                log("ANDROID_HOME: " + (androidHome != null ? androidHome : "not set"));
                String initialMessage = nodeNameField.getText().trim() + "\nCommand: " + commandPrefix + "\n" + EMOJI_PROCESS + " Appium start: PROCESS...";
                int messageId = sendTelegramMessageWithId(telegramToken, chatId, initialMessage);
                startAppiumServer();
                boolean success = isAppiumRunning(port);
                if (messageId != -1) {
                    String finalMessage = nodeNameField.getText().trim() + "\nCommand: " + commandPrefix + "\n" +
                            (success ? EMOJI_SUCCESS + " Appium start: SUCCESS" : EMOJI_FAILED + " Appium start: FAILED");
                    editTelegramMessage(telegramToken, chatId, messageId, finalMessage);
                } else {
                    sendTelegramMessage(telegramToken, chatId, nodeNameField.getText().trim() + "\n" +
                            (success ? EMOJI_SUCCESS + " Appium start: SUCCESS" : EMOJI_FAILED + " Appium start: FAILED"));
                }
            }
        } else if (commandPrefix.startsWith("/stopappium")) {
            String initialMessage = nodeNameField.getText().trim() + "\nCommand: " + commandPrefix + "\n" + EMOJI_PROCESS + " Appium stop: PROCESS...";
            int messageId = sendTelegramMessageWithId(telegramToken, chatId, initialMessage);
            stopAppiumServer();
            int port = parseAppiumPort();
            boolean success = isPortAvailable(port);
            if (messageId != -1) {
                String finalMessage = nodeNameField.getText().trim() + "\nCommand: " + commandPrefix + "\n" +
                        (success ? EMOJI_SUCCESS + " Appium stop: SUCCESS" : EMOJI_FAILED + " Appium stop: FAILED");
                editTelegramMessage(telegramToken, chatId, messageId, finalMessage);
            } else {
                sendTelegramMessage(telegramToken, chatId, nodeNameField.getText().trim() + "\n" +
                        (success ? EMOJI_SUCCESS + " Appium stop: SUCCESS" : EMOJI_FAILED + " Appium stop: FAILED"));
            }
        } else if (commandPrefix.startsWith("/rebootdevicesall") || commandPrefix.matches("/rebootdevices[0-4]")) {
            String initialMessage = nodeNameField.getText().trim() + "\nCommand: " + commandPrefix + "\nDevices reboot: PROCESS " + EMOJI_PROCESS;
            int messageId = sendTelegramMessageWithId(telegramToken, chatId, initialMessage);
            List<String> rebootedDevices = new ArrayList<>();
            try {
                Set<String> connectedDevices = getConnectedDevices();
                if (!isRunningAsAdmin()) {
                    log("Application not running as administrator. Reboot may fail.");
                    rebootedDevices.add("Failed: Not running as administrator " + EMOJI_FAILED);
                } else {
                    for (Device device : expectedDevices.values()) {
                        if (connectedDevices.contains(device.udid)) {
                            String adbPath = adbPathField.getText().trim();
                            String rebootCommand = adbPath.isEmpty() ? "adb -s " + device.udid + " shell setprop sys.powerctl reboot" : "\"" + adbPath + "\" -s " + device.udid + " shell setprop sys.powerctl reboot";
                            log("Executing: " + rebootCommand);
                            ProcessBuilder pb = new ProcessBuilder(adbPath.isEmpty() ?
                                    new String[]{"adb", "-s", device.udid, "shell", "setprop", "sys.powerctl", "reboot"} :
                                    new String[]{adbPath, "-s", device.udid, "shell", "setprop", "sys.powerctl", "reboot"});
                            pb.redirectErrorStream(true);
                            Process p = pb.start();
                            StringBuilder output = new StringBuilder();
                            try (BufferedReader reader = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                                String line;
                                while ((line = reader.readLine()) != null) {
                                    output.append(line).append("\n");
                                }
                            }
                            int exitCode = p.waitFor(15, java.util.concurrent.TimeUnit.SECONDS) ? p.exitValue() : -1;
                            if (exitCode == 0) {
                                log("Reboot command sent for " + device.udid + ", verifying...");
                                boolean deviceRebooted = verifyDeviceReboot(device.udid);
                                if (deviceRebooted) {
                                    log("Reboot verified for " + device.udid);
                                    rebootedDevices.add(device.udid + " rebooted successfully " + EMOJI_SUCCESS);
                                } else {
                                    log("Reboot verification failed for " + device.udid);
                                    rebootedDevices.add(device.udid + " failed (device not detected after timeout) " + EMOJI_FAILED);
                                }
                            } else {
                                log("Reboot command failed for " + device.udid + ", exit code: " + exitCode + ", output: " + output.toString());
                                rebootedDevices.add(device.udid + " failed (exit code: " + exitCode + ") " + EMOJI_FAILED);
                            }
                        } else {
                            rebootedDevices.add(device.udid + " not connected " + EMOJI_FAILED);
                        }
                    }
                }
            } catch (Exception e) {
                log("Error rebooting devices: " + e.getMessage());
                rebootedDevices.add("Error: " + e.getMessage() + " " + EMOJI_FAILED);
            }
            String finalMessage = nodeNameField.getText().trim() + "\nCommand: " + commandPrefix + "\n" + String.join("\n", rebootedDevices);
            if (messageId != -1) {
                editTelegramMessage(telegramToken, chatId, messageId, finalMessage);
            } else {
                sendTelegramMessage(telegramToken, chatId, finalMessage);
            }
        } else if (commandPrefix.equals("/rebootdevices")) {
            String initialMessage = nodeNameField.getText().trim() + "\nCommand: " + commandPrefix + "\nDevices reboot: PROCESS " + EMOJI_PROCESS;
            int messageId = sendTelegramMessageWithId(telegramToken, chatId, initialMessage);
                rebootSpecificDevices(command, telegramToken, chatId, messageId);
        } else if (commandPrefix.equals("/statusadb")) {
            reportAdbStatus(telegramToken, chatId);
        } else if (commandPrefix.equals("/statusappium") && nodeNumber.equals("0")) {
            reportAppiumStatus(telegramToken, chatId);
        } else if (commandPrefix.equals("/help") && nodeNumber.equals("0")) {
            sendHelpMessage(telegramToken, chatId);
        } else if (commandPrefix.equals("/logs")) {
            String fullCommand = commandParts.length > 1 ? commandPrefix + "\n" + commandParts[1] : command;
            sendDeviceLogs(fullCommand, nodeNumber, telegramToken, chatId);
        }
    }

    private void sendTelegramDocument(String telegramToken, String chatId, File file, String caption) {
        try {
            String urlString = "https://api.telegram.org/bot" + telegramToken + "/sendDocument";
            String boundary = "----" + System.currentTimeMillis();
            URL url = new URL(urlString);
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setDoOutput(true);
            conn.setRequestMethod("POST");
            conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary);
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(10000);

            try (OutputStream output = conn.getOutputStream();
                 PrintWriter writer = new PrintWriter(new OutputStreamWriter(output, "UTF-8"), true)) {

                writer.append("--" + boundary).append("\r\n");
                writer.append("Content-Disposition: form-data; name=\"chat_id\"").append("\r\n");
                writer.append("Content-Type: text/plain; charset=UTF-8").append("\r\n");
                writer.append("\r\n");
                writer.append(chatId).append("\r\n");

                writer.append("--" + boundary).append("\r\n");
                writer.append("Content-Disposition: form-data; name=\"caption\"").append("\r\n");
                writer.append("Content-Type: text/plain; charset=UTF-8").append("\r\n");
                writer.append("\r\n");
                writer.append(caption).append("\r\n");

                writer.append("--" + boundary).append("\r\n");
                writer.append("Content-Disposition: form-data; name=\"document\"; filename=\"" + file.getName() + "\"").append("\r\n");
                writer.append("Content-Type: text/plain").append("\r\n");
                writer.append("\r\n");
                writer.flush();

                try (FileInputStream inputStream = new FileInputStream(file)) {
                    byte[] buffer = new byte[4096];
                    int bytesRead;
                    while ((bytesRead = inputStream.read(buffer)) != -1) {
                        output.write(buffer, 0, bytesRead);
                    }
                    output.flush();
                }

                writer.append("\r\n");
                writer.append("--" + boundary + "--").append("\r\n");
                writer.flush();
            }

            int responseCode = conn.getResponseCode();
            if (responseCode == 200) {
                log("Telegram document sent: " + file.getName());
            } else {
                log("Telegram API error sending document: HTTP " + responseCode);
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getErrorStream()))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        log("Error response: " + line);
                    }
                }
            }
            conn.disconnect();
        } catch (Exception e) {
            log("Error sending Telegram document: " + e.getMessage());
        }
    }

    private void getDeviceLogs(String udid, String nodeNumber, String telegramToken, String chatId) {
        String adbPath = adbPathField.getText().trim();
        String logcatCommand = adbPath.isEmpty() ? "adb -s " + udid + " logcat -d" : "\"" + adbPath + "\" -s " + udid + " logcat -d";
        File logFile = new File(System.getProperty("java.io.tmpdir") + File.separator + "device_logs_" + udid + "_" + System.currentTimeMillis() + ".txt");

        log("Starting log retrieval for UDID: " + udid);
        log("Logcat command: " + logcatCommand);

        try {
            Set<String> connectedDevices = getConnectedDevices();
            if (!connectedDevices.contains(udid)) {
                log("Device " + udid + " not connected, aborting log retrieval.");
                sendTelegramMessage(telegramToken, chatId, nodeNameField.getText().trim() + "\nDevice " + udid + " not connected " + EMOJI_FAILED);
                return;
            }

            Device device = expectedDevices.get(udid);
            String sn = device != null ? device.sn : "Unknown SN";

            ProcessBuilder pb = new ProcessBuilder(adbPath.isEmpty() ?
                    new String[]{"adb", "-s", udid, "logcat", "-d"} :
                    new String[]{adbPath, "-s", udid, "logcat", "-d"});
            pb.redirectErrorStream(true);
            Process process = pb.start();

            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()));
                 FileWriter writer = new FileWriter(logFile)) {
                String line;
                int linesWritten = 0;
                while ((line = reader.readLine()) != null) {
                    writer.write(line + "\n");
                    linesWritten++;
                }
                log("Wrote " + linesWritten + " lines to " + logFile.getAbsolutePath());
            }

            int exitCode = process.waitFor(15, java.util.concurrent.TimeUnit.SECONDS) ? process.exitValue() : -1;
            if (exitCode == 0 && logFile.exists() && logFile.length() > 0) {
                log("Logcat completed successfully for " + udid + ", file size: " + logFile.length() + " bytes");
                String caption = "Logs for " + udid + " " + sn + " (" + nodeNameField.getText().trim() + ") " + EMOJI_SUCCESS;
                sendTelegramDocument(telegramToken, chatId, logFile, caption);
                if (logFile.delete()) {
                    log("Temporary log file deleted: " + logFile.getAbsolutePath());
                } else {
                    log("Failed to delete temporary log file: " + logFile.getAbsolutePath());
                }
            } else {
                log("Logcat failed for " + udid + ", exit code: " + exitCode + ", file size: " + (logFile.exists() ? logFile.length() : 0));
                sendTelegramMessage(telegramToken, chatId, nodeNameField.getText().trim() + "\nFailed to retrieve logs for " + udid + " (exit code: " + exitCode + ") " + EMOJI_FAILED);
                if (logFile.exists()) logFile.delete();
            }
        } catch (Exception e) {
            log("Exception retrieving logs for " + udid + ": " + e.getMessage());
            sendTelegramMessage(telegramToken, chatId, nodeNameField.getText().trim() + "\nError retrieving logs: " + e.getMessage() + " " + EMOJI_FAILED);
            if (logFile.exists()) logFile.delete();
        }
    }

    private void importExpectedDevicesFromCSV() {
        JFileChooser fileChooser = new JFileChooser();
        fileChooser.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("CSV files", "csv"));
        int result = fileChooser.showOpenDialog(this);

        if (result == JFileChooser.APPROVE_OPTION) {
            File file = fileChooser.getSelectedFile();
            try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
                String line;
                int imported = 0;
                int skipped = 0;

                line = reader.readLine();
                if (line != null && line.toLowerCase().contains("udid")) {
                    line = reader.readLine();
                }

                while (line != null) {
                    String[] parts = line.split(",");
                    if (parts.length >= 4) {
                        String udid = parts[0].trim().replaceAll("\"", "");
                        String sn = parts[1].trim().replaceAll("\"", "");
                        String id = parts[2].trim().replaceAll("\"", "");
                        String ip = parts[3].trim().replaceAll("\"", "");

                        if (!udid.isEmpty() && !sn.isEmpty() && !id.isEmpty() && !ip.isEmpty()) {
                            if (!expectedDevices.containsKey(udid)) {
                                Device device = new Device(udid, sn, id, ip);
                                expectedDevices.put(udid, device);
                                expectedDeviceModel.addElement(device.toString());
                                imported++;
                            } else {
                                skipped++;
                            }
                        }
                    }
                    line = reader.readLine();
                }

                saveConfig();
                log("Expected devices import completed: " + imported + " imported, " + skipped + " skipped.");
                JOptionPane.showMessageDialog(this,
                        "Import completed!\nImported: " + imported + "\nSkipped: " + skipped,
                        "Import Results",
                        JOptionPane.INFORMATION_MESSAGE);
            } catch (Exception e) {
                log("Error importing expected devices: " + e.getMessage());
                JOptionPane.showMessageDialog(this,
                        "Error importing devices: " + e.getMessage(),
                        "Import Error",
                        JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private void exportExpectedDevicesToCSV() {
        if (expectedDevices.isEmpty()) {
            JOptionPane.showMessageDialog(this, "No expected devices to export.", "Export", JOptionPane.WARNING_MESSAGE);
            return;
        }

        JFileChooser fileChooser = new JFileChooser();
        fileChooser.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("CSV files", "csv"));
        fileChooser.setSelectedFile(new File("expected_devices_" + new SimpleDateFormat("yyyyMMdd_HHmmss").format(new Date()) + ".csv"));

        int result = fileChooser.showSaveDialog(this);

        if (result == JFileChooser.APPROVE_OPTION) {
            File file = fileChooser.getSelectedFile();
            if (!file.getName().toLowerCase().endsWith(".csv")) {
                file = new File(file.getAbsolutePath() + ".csv");
            }

            try (FileWriter writer = new FileWriter(file)) {
                writer.write("UDID,SN,ID,IP\n");

                for (Device device : expectedDevices.values()) {
                    writer.write(String.format("\"%s\",\"%s\",\"%s\",\"%s\"\n",
                            device.udid, device.sn, device.id, device.ip));
                }

                log("Expected devices exported to: " + file.getAbsolutePath());
                JOptionPane.showMessageDialog(this,
                        "Expected devices exported successfully to:\n" + file.getAbsolutePath(),
                        "Export Complete",
                        JOptionPane.INFORMATION_MESSAGE);
            } catch (Exception e) {
                log("Error exporting expected devices: " + e.getMessage());
                JOptionPane.showMessageDialog(this,
                        "Error exporting devices: " + e.getMessage(),
                        "Export Error",
                        JOptionPane.ERROR_MESSAGE);
            }
        }
    }


    private boolean isRunningAsAdmin() {
        try {
            ProcessBuilder pb = new ProcessBuilder("cmd.exe", "/c", "net session >nul 2>&1");
            Process p = pb.start();
            int exitCode = p.waitFor(5, java.util.concurrent.TimeUnit.SECONDS) ? p.exitValue() : -1;
            return exitCode == 0;
        } catch (Exception e) {
            log("Error checking admin privileges: " + e.getMessage());
            return false;
        }
    }

    private void rebootSpecificDevices(String command, String telegramToken, String chatId, int messageId) {
        String[] parts = command.split("\\s+", 2);
        if (parts.length < 2 || parts[1].trim().isEmpty()) {
            log("No devices specified for /rebootdevices.");
            String errorMessage = nodeNameField.getText().trim() + "\nCommand: /rebootdevices\n" + EMOJI_FAILED + " No devices specified for reboot.";
            if (messageId != -1) {
                editTelegramMessage(telegramToken, chatId, messageId, errorMessage);
            } else {
                sendTelegramMessage(telegramToken, chatId, errorMessage);
            }
            return;
        }
        String identifier = parts[1].trim();
        String adbPath = adbPathField.getText().trim();
        StringBuilder message = new StringBuilder(nodeNameField.getText().trim() + "\nCommand: /rebootdevices\n");
        List<String> rebootedDevices = new ArrayList<>();
        Set<String> connectedDevices;
        try {
            connectedDevices = getConnectedDevices();
        } catch (IOException e) {
            log("Error getting connected devices: " + e.getMessage());
            String errorMessage = nodeNameField.getText().trim() + "\nCommand: /rebootdevices\n" + EMOJI_FAILED + " Error: " + e.getMessage();
            if (messageId != -1) {
                editTelegramMessage(telegramToken, chatId, messageId, errorMessage);
            } else {
                sendTelegramMessage(telegramToken, chatId, errorMessage);
            }
            return;
        }

        log("Processing reboot for identifier: " + identifier);
        Device targetDevice = null;
        for (Device device : expectedDevices.values()) {
            if (device.udid.equals(identifier) || device.sn.equals(identifier)) {
                targetDevice = device;
                break;
            }
        }

        if (targetDevice == null) {
            log("Device " + identifier + " not found in expected devices on this node.");
            String errorMessage = nodeNameField.getText().trim() + "\nCommand: /rebootdevices\n" + EMOJI_FAILED + " Device " + identifier + " not found.";
            if (messageId != -1) {
                editTelegramMessage(telegramToken, chatId, messageId, errorMessage);
            } else {
                sendTelegramMessage(telegramToken, chatId, errorMessage);
            }
            return;
        }

        if (!connectedDevices.contains(targetDevice.udid)) {
            log("Device " + targetDevice.udid + " is not connected or offline.");
            rebootedDevices.add(targetDevice.udid + " not connected or offline " + EMOJI_FAILED);
        } else if (!isRunningAsAdmin()) {
            log("Application not running as administrator. Reboot may fail.");
            rebootedDevices.add(targetDevice.udid + " failed (not running as administrator) " + EMOJI_FAILED);
        } else {
            String rebootCommand = adbPath.isEmpty() ? "adb -s " + targetDevice.udid + " shell setprop sys.powerctl reboot" : "\"" + adbPath + "\" -s " + targetDevice.udid + " shell setprop sys.powerctl reboot";
            try {
                log("Attempting reboot with command: " + rebootCommand);
                ProcessBuilder pb = new ProcessBuilder(adbPath.isEmpty() ?
                        new String[]{"adb", "-s", targetDevice.udid, "shell", "setprop", "sys.powerctl", "reboot"} :
                        new String[]{adbPath, "-s", targetDevice.udid, "shell", "setprop", "sys.powerctl", "reboot"});
                pb.redirectErrorStream(true);
                Process p = pb.start();
                StringBuilder output = new StringBuilder();
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        output.append(line).append("\n");
                    }
                }
                int exitCode = p.waitFor(15, java.util.concurrent.TimeUnit.SECONDS) ? p.exitValue() : -1;
                if (exitCode == 0) {
                    log("Reboot command sent successfully for " + targetDevice.udid);
                    log("Reboot command sent for " + targetDevice.udid + ", verifying...");
                    boolean deviceRebooted = verifyDeviceReboot(targetDevice.udid);
                    if (deviceRebooted) {
                        log("Reboot verified for " + targetDevice.udid);
                        rebootedDevices.add(targetDevice.udid + " rebooted successfully " + EMOJI_SUCCESS);
                    } else {
                        log("Reboot verification failed for " + targetDevice.udid);
                        rebootedDevices.add(targetDevice.udid + " failed (device not detected after timeout) " + EMOJI_FAILED);
                    }
                } else {
                    log("Reboot command failed for " + targetDevice.udid + ", exit code: " + exitCode + ", output: " + output.toString());
                    rebootedDevices.add(targetDevice.udid + " failed (exit code: " + exitCode + ") " + EMOJI_FAILED);
                }
            } catch (Exception e) {
                log("Exception during reboot of " + targetDevice.udid + ": " + e.getMessage());
                rebootedDevices.add(targetDevice.udid + " failed (" + e.getMessage() + ") " + EMOJI_FAILED);
            }
        }

        String finalMessage = message.append(String.join("\n", rebootedDevices)).toString();
        if (messageId != -1) {
            editTelegramMessage(telegramToken, chatId, messageId, finalMessage);
        } else {
            sendTelegramMessage(telegramToken, chatId, finalMessage);
        }
    }

    private boolean verifyDeviceReboot(String udid) {
        try {
            Thread.sleep(15000);
            long startTime = System.currentTimeMillis();
            long timeout = 3 * 60 * 1000;
            while (System.currentTimeMillis() - startTime < timeout) {
                Set<String> connectedDevices = getConnectedDevices();
                if (connectedDevices.contains(udid)) {
                    String adbPath = adbPathField.getText().trim();
                    String shellCommand = adbPath.isEmpty() ? "adb -s " + udid + " shell getprop sys.boot_completed" :
                            "\"" + adbPath + "\" -s " + udid + " shell getprop sys.boot_completed";
                    ProcessBuilder pb = new ProcessBuilder(adbPath.isEmpty() ?
                            new String[]{"adb", "-s", udid, "shell", "getprop", "sys.boot_completed"} :
                            new String[]{adbPath, "-s", udid, "shell", "getprop", "sys.boot_completed"});
                    pb.redirectErrorStream(true);
                    Process p = pb.start();
                    StringBuilder output = new StringBuilder();
                    try (BufferedReader reader = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                        String line;
                        while ((line = reader.readLine()) != null) {
                            output.append(line).append("\n");
                        }
                    }
                    int exitCode = p.waitFor(5, java.util.concurrent.TimeUnit.SECONDS) ? p.exitValue() : -1;
                    if (exitCode == 0 && output.toString().trim().equals("1")) {
                        log("Device " + udid + " fully booted (sys.boot_completed=1)");
                        return true;
                    }
                    log("Device " + udid + " detected but not fully booted, output: " + output.toString());
                } else {
                    log("Device " + udid + " not detected yet.");
                }
                Thread.sleep(5000);
            }
            log("Timeout waiting for device " + udid + " to reboot.");
            return false;
        } catch (Exception e) {
            log("Error verifying reboot for " + udid + ": " + e.getMessage());
            return false;
        }
    }

    private void sendDeviceLogs(String command, String nodeNumber, String telegramToken, String chatId) {
        String[] lines = command.split("\n");
        String identifier;

        if (lines.length == 1) {
            String[] parts = lines[0].split("\\s+", 2);
            if (parts.length < 2) {
                log("No device identifier specified for #logs.");
                sendTelegramMessage(telegramToken, chatId, nodeNameField.getText().trim() + "\nNo device identifier specified.");
                return;
            }
            identifier = parts[1].trim();
        } else {
            if (lines.length < 2 || lines[1].trim().isEmpty()) {
                log("No device identifier specified for #logs.");
                sendTelegramMessage(telegramToken, chatId, nodeNameField.getText().trim() + "\nNo device identifier specified.");
                return;
            }
            identifier = lines[1].trim();
        }

        String udid = null;
        log("Searching for device: " + identifier);
        for (Device device : expectedDevices.values()) {
            if (device.udid.equals(identifier) || device.sn.equals(identifier)) {
                udid = device.udid;
                log("Found device: " + udid);
                break;
            }
        }

        if (udid == null) {
            log("Device " + identifier + " not found in expected devices.");
            sendTelegramMessage(telegramToken, chatId, nodeNameField.getText().trim() + "\nDevice " + identifier + " not found.");
            return;
        }

        getDeviceLogs(udid, nodeNumber, telegramToken, chatId);
    }

    private void sendHelpMessage(String telegramToken, String chatId) {
        StringBuilder helpMessage = new StringBuilder("Commands:\n\n");
        helpMessage.append("/restartadball / /restartadb[0-4]\n");
        helpMessage.append("/restartappiumall / /restartappium[0-4]\n");
        helpMessage.append("/startappiumall / /startappium[0-4]\n");
        helpMessage.append("/stopappiumall / /stopappium[0-4]\n");
        helpMessage.append("/rebootdevicesall / /rebootdevices[0-4]\n");
        helpMessage.append("/rebootdevices (UDID or SN)\n");
        helpMessage.append("/statusadb\n");
        helpMessage.append("/statusappium\n");
        helpMessage.append("/logs (UDID or SN)\n");
        helpMessage.append("/help\n");
        sendTelegramMessage(telegramToken, chatId, helpMessage.toString());
    }

    private Set<String> getConnectedDevices() throws IOException {
        Set<String> devices = new HashSet<>();
        String adbPath = adbPathField.getText().trim();
        String adbCommand = adbPath.isEmpty() ? "adb devices" : "\"" + adbPath + "\" devices";

        Process process = Runtime.getRuntime().exec(adbCommand);
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.contains("\tdevice")) {
                    devices.add(line.split("\t")[0]);
                }
            }
        }
        return devices;
    }

    private boolean waitForAppiumFarmFree(String appiumFarmUrl) throws InterruptedException {
        long checkInterval = parseTimerField(checkIntervalField, 1) * 60000L;
        while (true) {
            int status = checkAppiumBusyDevices(appiumFarmUrl);
            if (status == 0) {
                log("Appium farm is free.");
                return true;
            } else if (status == -1) {
                log("Appium farm unavailable.");
                return false;
            }
            log("Appium farm has busy devices. Waiting...");
            Thread.sleep(checkInterval);
        }
    }

    private int checkAppiumBusyDevices(String appiumFarmUrl) {
        try {
            URL url = new URL(appiumFarmUrl);
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(5000);

            int responseCode = conn.getResponseCode();
            if (responseCode != 200) {
                return -1;
            }

            StringBuilder jsonResponse = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream()))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    jsonResponse.append(line);
                }
            }

            JSONArray devices = new JSONArray(jsonResponse.toString());
            for (int i = 0; i < devices.length(); i++) {
                if (devices.getJSONObject(i).getBoolean("busy")) {
                    return 1;
                }
            }
            return 0;
        } catch (Exception e) {
            log("Error checking Appium farm: " + e.getMessage());
            return -1;
        }
    }

    private boolean restartADBServer() {
        String adbPath = adbPathField.getText().trim();
        String killCommand = adbPath.isEmpty() ? "adb kill-server" : "\"" + adbPath + "\" kill-server";
        String startCommand = adbPath.isEmpty() ? "adb start-server" : "\"" + adbPath + "\" start-server";

        try {
            log("Killing ADB server...");
            Process killProcess = Runtime.getRuntime().exec(killCommand);
            killProcess.waitFor(5, java.util.concurrent.TimeUnit.SECONDS);
            Thread.sleep(3000);
            log("Starting ADB server...");
            Process startProcess = Runtime.getRuntime().exec(startCommand);
            startProcess.waitFor(5, java.util.concurrent.TimeUnit.SECONDS);
            Set<String> devices = getConnectedDevices();
            log("ADB restarted successfully. Devices: " + devices);
            return true;
        } catch (Exception e) {
            log("Error restarting ADB: " + e.getMessage());
            return false;
        }
    }

    private void restartADBServerManually() {
        boolean success = restartADBServer();
        if (success) {
            adbRestartedRecently = true;
            log("Manual ADB restart completed.");
        } else {
            log("Manual ADB restart failed.");
        }
    }

    private Integer findCmdPidByTitle(String title) {
        try {
            ProcessBuilder pb = new ProcessBuilder("cmd.exe", "/c", "tasklist /V /FI \"IMAGENAME eq cmd.exe\" /FO CSV");
            Process process = pb.start();

            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (line.contains(title)) {
                        String[] parts = line.split(",");
                        if (parts.length > 1) {
                            String pidStr = parts[1].replaceAll("\"", "").trim();
                            return Integer.parseInt(pidStr);
                        }
                    }
                }
            }
            process.waitFor(5, java.util.concurrent.TimeUnit.SECONDS);
        } catch (Exception e) {
            log("Error finding CMD PID: " + e.getMessage());
        }
        return null;
    }


    private void startAppiumServer() {
        int port = parseAppiumPort();
        if (isAppiumRunning(port)) {
            log("Appium already running on port " + port + ", skipping start.");
            return;
        }

        String appiumCommand = appiumCommandField.getText().trim();
        String appiumPath = appiumPathField.getText().trim();
        String androidSdkPath = androidSdkPathField.getText().trim();
        if (appiumCommand.isEmpty()) {
            log("No Appium command provided.");
            return;
        }

        try {
            if (appiumCmdProcess != null && appiumCmdProcess.isAlive()) {
                log("Closing previous Appium CMD window...");
                appiumCmdProcess.destroyForcibly();
                Thread.sleep(1000);
            }

            String fullCommand = appiumPath.isEmpty() ? "appium " + appiumCommand : "node \"" + appiumPath + "\" " + appiumCommand;
            String cmdTitle = "Appium" + System.currentTimeMillis();
            currentCmdTitle = cmdTitle;

            String batContent = "@echo off\n" +
                    "title " + cmdTitle + "\n" +
                    (androidSdkPath.isEmpty() ? "" : "set ANDROID_HOME=" + androidSdkPath + "\n") +
                    fullCommand + "\n" +
                    "pause";

            File tempBat = File.createTempFile("appium_start", ".bat");
            tempBat.deleteOnExit();
            try (FileWriter writer = new FileWriter(tempBat)) {
                writer.write(batContent);
            }

            ProcessBuilder pb = new ProcessBuilder("cmd.exe", "/c", "start", "\"" + cmdTitle + "\"", "cmd.exe", "/c", tempBat.getAbsolutePath());

            Map<String, String> env = pb.environment();
            if (!androidSdkPath.isEmpty()) {
                env.put("ANDROID_HOME", androidSdkPath);
            } else {
                String systemAndroidHome = System.getenv("ANDROID_HOME");
                if (systemAndroidHome != null && !systemAndroidHome.isEmpty()) {
                    env.put("ANDROID_HOME", systemAndroidHome);
                }
            }

            appiumCmdProcess = pb.start();
            log("Appium starting with command: " + fullCommand + " in window: " + cmdTitle);

            Thread.sleep(2000);
            currentCmdPid = findCmdPidByTitle(cmdTitle);
            if (currentCmdPid != null) {
                log("Found CMD window PID: " + currentCmdPid);
            }

            long startTime = System.currentTimeMillis();
            long timeout = 60000;
            while (System.currentTimeMillis() - startTime < timeout) {
                if (isAppiumRunning(port)) {
                    isAppiumRunning = true;
                    startAppiumButton.setEnabled(false);
                    stopAppiumButton.setEnabled(true);
                    restartAppiumButton.setEnabled(true);
                    log("Appium started on port " + port);
                    return;
                }
                Thread.sleep(2000);
            }
            log("Appium failed to start within 60 seconds.");
            if (appiumCmdProcess != null) {
                appiumCmdProcess.destroyForcibly();
                appiumCmdProcess = null;
            }
            currentCmdTitle = null;
            currentCmdPid = null;
        } catch (Exception e) {
            log("Error starting Appium: " + e.getMessage());
            if (appiumCmdProcess != null) {
                appiumCmdProcess.destroyForcibly();
                appiumCmdProcess = null;
            }
            currentCmdTitle = null;
            currentCmdPid = null;
        }
    }

    private boolean isAppiumRunning(int port) {
        try {
            URL url = new URL("http://localhost:" + port + "/wd/hub/status");
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(1000);
            conn.setReadTimeout(1000);
            int responseCode = conn.getResponseCode();
            conn.disconnect();
            return responseCode == 200;
        } catch (IOException e) {
            return false;
        }
    }

    private void stopAppiumServer() {
        int port = parseAppiumPort();

        try {
            if (currentCmdPid != null) {
                try {
                    Runtime.getRuntime().exec("taskkill /F /PID " + currentCmdPid);
                    log("Closed CMD window with PID: " + currentCmdPid);
                    Thread.sleep(1000);
                } catch (Exception ex) {
                    log("Error closing CMD window by PID: " + ex.getMessage());
                }
            }

            if (currentCmdTitle != null) {
                try {
                    Runtime.getRuntime().exec("taskkill /F /FI \"WINDOWTITLE eq " + currentCmdTitle + "\"");
                    log("Closed CMD window with title: " + currentCmdTitle);
                    Thread.sleep(1000);
                } catch (Exception ex) {
                    log("Error closing CMD window by title: " + ex.getMessage());
                }
            }

            if (appiumCmdProcess != null && appiumCmdProcess.isAlive()) {
                log("Closing Appium CMD window...");
                appiumCmdProcess.destroyForcibly();
                Thread.sleep(1000);
            }

            String pid = getPidByPort(port);
            if (pid == null) {
                log("No process found listening on port " + port + ".");
                ProcessBuilder pbNode = new ProcessBuilder("cmd.exe", "/c", "taskkill /F /IM node.exe");
                Process pNode = pbNode.start();
                int nodeExitCode = pNode.waitFor(5, java.util.concurrent.TimeUnit.SECONDS) ? pNode.exitValue() : -1;
                if (nodeExitCode == 0) {
                    log("Terminated all node.exe processes as fallback.");
                    Thread.sleep(2000);
                    if (isPortAvailable(port)) {
                        log("Appium stopped by terminating node.exe.");
                    }
                } else {
                    log("Failed to terminate node.exe, exit code: " + nodeExitCode);
                }
            } else {
                log("Found PID " + pid + " for port " + port + ". Terminating...");
                ProcessBuilder pbPid = new ProcessBuilder("cmd.exe", "/c", "taskkill /F /PID " + pid);
                Process pPid = pbPid.start();
                int pidExitCode = pPid.waitFor(5, java.util.concurrent.TimeUnit.SECONDS) ? pPid.exitValue() : -1;
                if (pidExitCode == 0) {
                    log("Successfully terminated PID " + pid + ".");
                    Thread.sleep(2000);
                    if (isPortAvailable(port)) {
                        log("Appium stopped successfully.");
                    } else {
                        log("Port " + port + " still in use after terminating PID " + pid + ".");
                    }
                } else {
                    log("Failed to terminate PID " + pid + ", exit code: " + pidExitCode);
                }
            }

            try {
                Runtime.getRuntime().exec("taskkill /F /FI \"WINDOWTITLE eq C:\\Windows\\System32\\cmd.exe\"");
                log("Cleaned up orphaned CMD windows");
            } catch (Exception ex) {
                log("Error cleaning up orphaned CMD windows: " + ex.getMessage());
            }

            currentCmdTitle = null;
            currentCmdPid = null;

            isAppiumRunning = false;
            startAppiumButton.setEnabled(true);
            stopAppiumButton.setEnabled(false);
            restartAppiumButton.setEnabled(false);
            if (appiumProcess != null) {
                appiumProcess.destroy();
                appiumProcess = null;
            }

            log("Appium server stopped and CMD window closed.");
        } catch (Exception e) {
            log("Error stopping Appium: " + e.getMessage());
        }
    }

    private boolean restartAppiumServer() {
        String appiumCommand = appiumCommandField.getText().trim();
        if (appiumCommand.isEmpty()) {
            log("No Appium command provided.");
            return false;
        }
        stopAppiumServer();
        try {
            Thread.sleep(3000);
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        }
        startAppiumServer();
        int port = parseAppiumPort();
        return isAppiumRunning(port);
    }

    private int parseAppiumPort() {
        try {
            String portText = appiumPortField.getText().trim();
            if (portText.isEmpty()) return 4723;
            int port = Integer.parseInt(portText);
            if (port < 1 || port > 65535) {
                log("Invalid port: " + port + ". Using default 4723.");
                return 4723;
            }
            return port;
        } catch (NumberFormatException e) {
            log("Invalid port format: " + appiumPortField.getText() + ". Using default 4723.");
            return 4723;
        }
    }

    private boolean isPortInUse(int port) {
        try {
            Process process = Runtime.getRuntime().exec("netstat -aon | findstr :" + port);
            BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()));
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.contains("LISTENING")) {
                    reader.close();
                    return true;
                }
            }
            reader.close();
            return false;
        } catch (IOException e) {
            log("Error checking port " + port + ": " + e.getMessage());
            return false;
        }
    }

    private boolean isPortAvailable(int port) {
        return !isPortInUse(port);
    }

    private String getPidByPort(int port) {
        try {
            ProcessBuilder pb = new ProcessBuilder("cmd.exe", "/c", "netstat -aon | findstr :" + port);
            Process process = pb.start();
            StringBuilder output = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    output.append(line).append("\n");
                }
            }
            process.waitFor(5, java.util.concurrent.TimeUnit.SECONDS);

            String[] lines = output.toString().split("\n");
            for (String line : lines) {
                if (line.contains("LISTENING")) {
                    String[] parts = line.trim().split("\\s+");
                    String pid = parts[parts.length - 1];
                    log("Found PID " + pid + " for port " + port + " in line: " + line);
                    return pid;
                }
            }
            log("No LISTENING process found for port " + port + ". Output: " + output.toString());
            return null;
        } catch (Exception e) {
            log("Error finding PID for port " + port + ": " + e.getMessage());
            return null;
        }
    }

    private void rebootDevices() {
        String adbPath = adbPathField.getText().trim();
        try {
            Set<String> connectedDevices = getConnectedDevices();
            log("Connected devices for reboot: " + connectedDevices);
            for (Device device : expectedDevices.values()) {
                if (connectedDevices.contains(device.udid)) {
                    String rebootCommand = adbPath.isEmpty() ? "adb -s " + device.udid + " shell setprop sys.powerctl reboot" : "\"" + adbPath + "\" -s " + device.udid + " shell setprop sys.powerctl reboot";
                    log("Executing reboot command: " + rebootCommand);
                    ProcessBuilder pb = new ProcessBuilder(adbPath.isEmpty() ?
                            new String[]{"adb", "-s", device.udid, "shell", "setprop", "sys.powerctl", "reboot"} :
                            new String[]{adbPath, "-s", device.udid, "shell", "setprop", "sys.powerctl", "reboot"});
                    pb.redirectErrorStream(true);
                    Process p = pb.start();

                    StringBuilder output = new StringBuilder();
                    try (BufferedReader reader = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                        String line;
                        while ((line = reader.readLine()) != null) {
                            output.append(line).append("\n");
                        }
                    }
                    int exitCode = p.waitFor(5, java.util.concurrent.TimeUnit.SECONDS) ? p.exitValue() : -1;
                    if (exitCode == 0) {
                        log("Reboot successful for " + device.udid);
                    } else {
                        log("Reboot failed for " + device.udid + ", exit code: " + exitCode + ", output: " + output.toString());
                    }
                } else {
                    log("Device " + device.udid + " not connected, skipping reboot.");
                }
            }
        } catch (Exception e) {
            log("Error rebooting devices: " + e.getMessage());
        }
    }

    private void reportAdbStatus(String telegramToken, String chatId) {
        try {
            if (telegramToken.isEmpty() || chatId.isEmpty()) {
                log("Error: Telegram token or chat ID missing, cannot report ADB status.");
                sendTelegramMessage(telegramToken, chatId, nodeNameField.getText().trim() + "\nError: Telegram token or chat ID missing. " + EMOJI_FAILED);
                return;
            }
            log("Fetching connected devices for ADB status report...");
            Set<String> current = getConnectedDevices();
            log("Current devices: " + current);
            StringBuilder message = new StringBuilder(nodeNameField.getText().trim() + "\n");
            List<String> missing = new ArrayList<>();
            log("Expected devices: " + expectedDevices.keySet());
            for (Device device : expectedDevices.values()) {
                if (!current.contains(device.udid)) {
                    missing.add(device.udid);
                }
            }
            if (expectedDevices.isEmpty()) {
                message.append("No devices configured. " + EMOJI_FAILED);
            } else if (missing.isEmpty()) {
                message.append("All the athletes are here! " + EMOJI_SUCCESS);
            } else {
                message.append("Missing devices: ").append(String.join(", ", missing)).append(" ").append(EMOJI_FAILED);
            }
            log("Sending ADB status message: " + message.toString());
            sendTelegramMessage(telegramToken, chatId, message.toString());
        } catch (IOException e) {
            log("Error reporting ADB status: " + e.getMessage());
            sendTelegramMessage(telegramToken, chatId, nodeNameField.getText().trim() + "\nError reporting ADB status: " + e.getMessage() + " " + EMOJI_FAILED);
        }
    }

    private void reportAppiumStatus(String telegramToken, String chatId) {
        String farmUrl = appiumFarmUrlField.getText().trim();
        StringBuilder message = new StringBuilder();
        try {
            if (telegramToken.isEmpty() || chatId.isEmpty()) {
                log("Error: Telegram token or chat ID missing, cannot report Appium status.");
                message.append(EMOJI_FAILED + " Error: Telegram token or chat ID missing.");
                sendTelegramMessage(telegramToken, chatId, message.toString());
                return;
            }
            if (farmUrl.isEmpty()) {
                log("Error: Appium farm URL not configured.");
                message.append(EMOJI_FAILED + " Error: Appium farm URL not configured.");
                sendTelegramMessage(telegramToken, chatId, message.toString());
                return;
            }

            log("Fetching Appium farm status from: " + farmUrl);
            URL url = new URL(farmUrl);
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(5000);
            int responseCode = conn.getResponseCode();
            log("Appium farm HTTP response code: " + responseCode);

            if (responseCode != 200) {
                log("Appium farm returned HTTP " + responseCode);
                message.append(EMOJI_FAILED + " Appium farm unavailable: HTTP " + responseCode);
                sendTelegramMessage(telegramToken, chatId, message.toString());
                return;
            }

            StringBuilder response = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    response.append(line);
                }
            }
            conn.disconnect();
            log("Appium farm response: " + response.toString());

            JSONArray devices;
            try {
                devices = new JSONArray(response.toString());
            } catch (Exception e) {
                log("Error parsing Appium farm response as JSON: " + e.getMessage());
                message.append(EMOJI_FAILED + " Error parsing Appium farm response: " + e.getMessage());
                sendTelegramMessage(telegramToken, chatId, message.toString());
                return;
            }

            Set<String> farmDevices = new HashSet<>();
            for (int i = 0; i < devices.length(); i++) {
                try {
                    JSONObject device = devices.getJSONObject(i);
                    if (!device.has("udid")) {
                        log("Device at index " + i + " missing 'udid' field: " + device.toString());
                        continue;
                    }
                    String udid = device.getString("udid");
                    farmDevices.add(udid);
                } catch (Exception e) {
                    log("Error processing device at index " + i + ": " + e.getMessage());
                }
            }
            log("Farm devices: " + farmDevices);

            List<String> missingDevices = new ArrayList<>();
            for (Device device : allDevices.values()) {
                if (!farmDevices.contains(device.udid)) {
                    missingDevices.add(EMOJI_FAILED + " " + device.toTelegramFormat());
                }
            }
            log("Missing devices: " + missingDevices);

            message.append("Connected devices in Appium farm: ").append(farmDevices.size()).append("\n");
            message.append("Expected devices in Appium farm: ").append(allDevices.size()).append("\n");

            if (missingDevices.isEmpty() && !allDevices.isEmpty()) {
                message.append("\n").append(EMOJI_SUCCESS + " All devices is ready!");
            } else if (!missingDevices.isEmpty()) {
                message.append("\n").append(String.join("\n", missingDevices));
            } else if (allDevices.isEmpty()) {
                message.append("\n").append(EMOJI_FAILED + " No devices configured for Appium farm.");
            }

            String finalMessage = message.toString();
            if (finalMessage.length() > 4096) {
                log("Message length (" + finalMessage.length() + ") exceeds Telegram limit of 4096 characters. Splitting...");
                sendSplitTelegramMessages(telegramToken, chatId, finalMessage);
            } else {
                log("Sending Appium status message: " + finalMessage);
                sendTelegramMessage(telegramToken, chatId, finalMessage);
            }
        } catch (Exception e) {
            log("Error reporting Appium status: " + e.getMessage());
            message.append(EMOJI_FAILED + " Appium farm unavailable: ").append(e.getMessage());
            sendTelegramMessage(telegramToken, chatId, message.toString());
        }
    }

    private void sendSplitTelegramMessages(String telegramToken, String chatId, String message) {
        int maxLength = 4096;
        List<String> messageParts = new ArrayList<>();
        String[] lines = message.split("\n");
        StringBuilder currentPart = new StringBuilder();
        int partNumber = 1;

        for (String line : lines) {
            if (currentPart.length() + line.length() + 1 > maxLength) {
                messageParts.add(currentPart.toString());
                currentPart = new StringBuilder(nodeNameField.getText().trim() + "\nPart " + partNumber + ":\n");
                partNumber++;
            }
            currentPart.append(line).append("\n");
        }

        if (currentPart.length() > 0) {
            messageParts.add(currentPart.toString());
        }

        log("Splitting message into " + messageParts.size() + " parts.");
        for (int i = 0; i < messageParts.size(); i++) {
            String part = messageParts.get(i);
            log("Sending message part " + (i + 1) + " (length: " + part.length() + ")");
            sendTelegramMessage(telegramToken, chatId, part);
            try {
                Thread.sleep(1000);
            } catch (InterruptedException e) {
                log("Error during message part sending delay: " + e.getMessage());
            }
        }
    }

    private void addDevice() {
        String udid = udidField.getText().trim();
        String sn   = snField.getText().trim();
        String id   = idField.getText().trim();
        String ip   = ipField.getText().trim();

        if (udid.isEmpty() || sn.isEmpty() || id.isEmpty() || ip.isEmpty()) {
            log("Error: All fields must be filled.");
            return;
        }

        if (isEditingExpected) {
            Device device = new Device(udid, sn, id, ip);
            expectedDevices.put(udid, device);
            expectedDeviceModel.addElement(device.toString());
            saveConfig();
            log("Edited device: " + udid);
            isEditingExpected = false;
            editingUdid = null;
            addDeviceButton.setText("Add");
        } else {
            if (!expectedDevices.containsKey(udid)) {
                Device device = new Device(udid, sn, id, ip);
                expectedDevices.put(udid, device);
                expectedDeviceModel.addElement(device.toString());
                saveConfig();
                log("Added device: " + udid);
            } else {
                log("Error: " + udid + " already exists");
            }
        }
        udidField.setText("");
        snField.setText("");
        idField.setText("");
        ipField.setText("");
        addDeviceButton.setEnabled(false);
    }


    private void removeDevice() {
        String selected = expectedDeviceList.getSelectedValue();
        if (selected != null) {
            String udid = selected.split(" ")[0];
            expectedDevices.remove(udid);
            expectedDeviceModel.removeElement(selected);
            notifiedMissingDevices.remove(udid);
            log("Removed " + udid + " from expected devices.");
            saveConfig();
        }
    }

    private void showAllDevicesWindow() {
        JFrame allDevicesFrame = new JFrame("All Devices");
        allDevicesFrame.setSize(600, 500);
        allDevicesFrame.setLayout(new BorderLayout());
        allDevicesFrame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);

        JPanel importExportPanel = new JPanel(new FlowLayout());
        importExportPanel.setBackground(new Color(40, 44, 52));

        JButton importButton = new JButton("Import from CSV");
        JButton exportButton = new JButton("Export to CSV");
        JButton clearAllButton = new JButton("Clear All");
        JButton copyFromExpectedButton = new JButton("Copy from Expected");

        importButton.addActionListener(e -> importDevicesFromCSV());
        exportButton.addActionListener(e -> exportDevicesToCSV());
        clearAllButton.addActionListener(e -> {
            if (JOptionPane.showConfirmDialog(allDevicesFrame,
                    "Are you sure you want to clear all devices?",
                    "Confirm Clear",
                    JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) {
                allDevices.clear();
                allDeviceModel.clear();
                saveConfig();
                log("All devices cleared.");
            }
        });
        copyFromExpectedButton.addActionListener(e -> {
            for (Device device : expectedDevices.values()) {
                if (!allDevices.containsKey(device.udid)) {
                    allDevices.put(device.udid, device);
                    allDeviceModel.addElement(device.toString());
                }
            }
            saveConfig();
            log("Copied " + expectedDevices.size() + " devices from expected list.");
        });

        importExportPanel.add(importButton);
        importExportPanel.add(exportButton);
        importExportPanel.add(clearAllButton);
        importExportPanel.add(copyFromExpectedButton);

        JPanel inputPanel = new JPanel(new GridBagLayout());
        inputPanel.setBackground(new Color(40, 44, 52));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(3, 2, 3, 2);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        udidAllField = new JTextField(20);
        udidAllField.setBackground(new Color(60, 70, 80));
        udidAllField.setForeground(new Color(220, 220, 220));
        gbc.gridx = 0; gbc.gridy = 0;
        inputPanel.add(new JLabel("UDID:") {{ setForeground(new Color(220, 220, 220)); }}, gbc);
        gbc.gridx = 1;
        inputPanel.add(udidAllField, gbc);

        snAllField = new JTextField(20);
        snAllField.setBackground(new Color(60, 70, 80));
        snAllField.setForeground(new Color(220, 220, 220));
        gbc.gridx = 0; gbc.gridy = 1;
        inputPanel.add(new JLabel("SN:") {{ setForeground(new Color(220, 220, 220)); }}, gbc);
        gbc.gridx = 1;
        inputPanel.add(snAllField, gbc);

        idAllField = new JTextField(20);
        idAllField.setBackground(new Color(60, 70, 80));
        idAllField.setForeground(new Color(220, 220, 220));
        gbc.gridx = 0; gbc.gridy = 2;
        inputPanel.add(new JLabel("ID:") {{ setForeground(new Color(220, 220, 220)); }}, gbc);
        gbc.gridx = 1;
        inputPanel.add(idAllField, gbc);

        ipAllField = new JTextField(20);
        ipAllField.setBackground(new Color(60, 70, 80));
        ipAllField.setForeground(new Color(220, 220, 220));
        gbc.gridx = 0; gbc.gridy = 3;
        inputPanel.add(new JLabel("IP:") {{ setForeground(new Color(220, 220, 220)); }}, gbc);
        gbc.gridx = 1;
        inputPanel.add(ipAllField, gbc);

        addAllDeviceButton = new JButton("Add");
        addAllDeviceButton.setEnabled(false);
        gbc.gridx = 1; gbc.gridy = 4;
        gbc.fill = GridBagConstraints.NONE;
        inputPanel.add(addAllDeviceButton, gbc);

        allDeviceModel = new DefaultListModel<>();
        allDeviceList = new JList<>(allDeviceModel);
        allDeviceList.setBackground(new Color(60, 70, 80));
        allDeviceList.setForeground(new Color(220, 220, 220));
        for (Device device : allDevices.values()) {
            allDeviceModel.addElement(device.toString());
        }
        JScrollPane listScrollPane = new JScrollPane(allDeviceList);

        JButton removeAllDeviceButton = new JButton("Remove Selected");
        JButton editDeviceButton = new JButton("Edit Selected");
        JPanel buttonPanel = new JPanel();
        buttonPanel.setBackground(new Color(40, 44, 52));
        buttonPanel.add(removeAllDeviceButton);
        buttonPanel.add(editDeviceButton);

        JPanel topPanel = new JPanel(new BorderLayout());
        topPanel.add(importExportPanel, BorderLayout.NORTH);
        topPanel.add(inputPanel, BorderLayout.SOUTH);

        allDevicesFrame.add(topPanel, BorderLayout.NORTH);
        allDevicesFrame.add(listScrollPane, BorderLayout.CENTER);
        allDevicesFrame.add(buttonPanel, BorderLayout.SOUTH);

        udidAllField.addKeyListener(new java.awt.event.KeyAdapter() {
            public void keyReleased(java.awt.event.KeyEvent evt) { checkAllInputFields(); }
        });
        snAllField.addKeyListener(new java.awt.event.KeyAdapter() {
            public void keyReleased(java.awt.event.KeyEvent evt) { checkAllInputFields(); }
        });
        idAllField.addKeyListener(new java.awt.event.KeyAdapter() {
            public void keyReleased(java.awt.event.KeyEvent evt) { checkAllInputFields(); }
        });
        ipAllField.addKeyListener(new java.awt.event.KeyAdapter() {
            public void keyReleased(java.awt.event.KeyEvent evt) { checkAllInputFields(); }
        });

        addAllDeviceButton.addActionListener(e -> {
            String udid = udidAllField.getText().trim();
            String sn = snAllField.getText().trim();
            String id = idAllField.getText().trim();
            String ip = ipAllField.getText().trim();
            if (!udid.isEmpty() && !sn.isEmpty() && !id.isEmpty() && !ip.isEmpty()) {
                if (!allDevices.containsKey(udid)) {
                    Device device = new Device(udid, sn, id, ip);
                    allDevices.put(udid, device);
                    allDeviceModel.addElement(device.toString());
                    log("Added " + udid + " to all devices.");
                    saveConfig();
                    udidAllField.setText("");
                    snAllField.setText("");
                    idAllField.setText("");
                    ipAllField.setText("");
                    addAllDeviceButton.setEnabled(false);
                } else {
                    log("Error: " + udid + " already in all devices.");
                }
            }
        });

        removeAllDeviceButton.addActionListener(e -> {
            String selected = allDeviceList.getSelectedValue();
            if (selected != null) {
                String udid = selected.split(" ")[0];
                allDevices.remove(udid);
                allDeviceModel.removeElement(selected);
                log("Removed " + udid + " from all devices.");
                saveConfig();
            }
        });

        editDeviceButton.addActionListener(e -> {
            String selected = allDeviceList.getSelectedValue();
            if (selected != null) {
                String udid = selected.split(" ")[0];
                Device device = allDevices.get(udid);
                if (device != null) {
                    udidAllField.setText(device.udid);
                    snAllField.setText(device.sn);
                    idAllField.setText(device.id);
                    ipAllField.setText(device.ip);
                    allDevices.remove(udid);
                    allDeviceModel.removeElement(selected);
                    checkAllInputFields();
                }
            }
        });

        allDevicesFrame.setVisible(true);
    }

    private void importDevicesFromCSV() {
        JFileChooser fileChooser = new JFileChooser();
        fileChooser.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("CSV files", "csv"));
        int result = fileChooser.showOpenDialog(this);

        if (result == JFileChooser.APPROVE_OPTION) {
            File file = fileChooser.getSelectedFile();
            try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
                String line;
                int imported = 0;
                int skipped = 0;

                line = reader.readLine();
                if (line != null && line.toLowerCase().contains("udid")) {
                    line = reader.readLine();
                }

                while (line != null) {
                    String[] parts = line.split(",");
                    if (parts.length >= 4) {
                        String udid = parts[0].trim().replaceAll("\"", "");
                        String sn = parts[1].trim().replaceAll("\"", "");
                        String id = parts[2].trim().replaceAll("\"", "");
                        String ip = parts[3].trim().replaceAll("\"", "");

                        if (!udid.isEmpty() && !sn.isEmpty() && !id.isEmpty() && !ip.isEmpty()) {
                            if (!allDevices.containsKey(udid)) {
                                Device device = new Device(udid, sn, id, ip);
                                allDevices.put(udid, device);
                                if (allDeviceModel != null) {
                                    allDeviceModel.addElement(device.toString());
                                }
                                imported++;
                            } else {
                                skipped++;
                            }
                        }
                    }
                    line = reader.readLine();
                }

                saveConfig();
                log("Import completed: " + imported + " devices imported, " + skipped + " skipped (duplicates).");
                JOptionPane.showMessageDialog(this,
                        "Import completed!\nImported: " + imported + "\nSkipped: " + skipped,
                        "Import Results",
                        JOptionPane.INFORMATION_MESSAGE);
            } catch (Exception e) {
                log("Error importing devices: " + e.getMessage());
                JOptionPane.showMessageDialog(this,
                        "Error importing devices: " + e.getMessage(),
                        "Import Error",
                        JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private void exportDevicesToCSV() {
        if (allDevices.isEmpty()) {
            JOptionPane.showMessageDialog(this, "No devices to export.", "Export", JOptionPane.WARNING_MESSAGE);
            return;
        }

        JFileChooser fileChooser = new JFileChooser();
        fileChooser.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("CSV files", "csv"));
        fileChooser.setSelectedFile(new File("devices_" + new SimpleDateFormat("yyyyMMdd_HHmmss").format(new Date()) + ".csv"));

        int result = fileChooser.showSaveDialog(this);

        if (result == JFileChooser.APPROVE_OPTION) {
            File file = fileChooser.getSelectedFile();
            if (!file.getName().toLowerCase().endsWith(".csv")) {
                file = new File(file.getAbsolutePath() + ".csv");
            }

            try (FileWriter writer = new FileWriter(file)) {
                writer.write("UDID,SN,ID,IP\n");

                for (Device device : allDevices.values()) {
                    writer.write(String.format("\"%s\",\"%s\",\"%s\",\"%s\"\n",
                            device.udid, device.sn, device.id, device.ip));
                }

                log("Devices exported to: " + file.getAbsolutePath());
                JOptionPane.showMessageDialog(this,
                        "Devices exported successfully to:\n" + file.getAbsolutePath(),
                        "Export Complete",
                        JOptionPane.INFORMATION_MESSAGE);
            } catch (Exception e) {
                log("Error exporting devices: " + e.getMessage());
                JOptionPane.showMessageDialog(this,
                        "Error exporting devices: " + e.getMessage(),
                        "Export Error",
                        JOptionPane.ERROR_MESSAGE);
            }
        }
    }



    private void checkAllInputFields() {
        addAllDeviceButton.setEnabled(!udidAllField.getText().trim().isEmpty() &&
                !snAllField.getText().trim().isEmpty() &&
                !idAllField.getText().trim().isEmpty() &&
                !ipAllField.getText().trim().isEmpty());
    }

    private void clearInputFields() {
        udidField.setText("");
        snField.setText("");
        idField.setText("");
        ipField.setText("");
        addDeviceButton.setEnabled(false);
    }

    private void loadConfig() {
        try {
            File file = new File(CONFIG_FILE);
            if (file.exists()) {
                StringBuilder content = new StringBuilder();
                try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        content.append(line);
                    }
                }
                JSONObject json = new JSONObject(content.toString());
                if (json.has("adbPath")) adbPathField.setText(json.getString("adbPath"));
                if (json.has("appiumPath")) appiumPathField.setText(json.getString("appiumPath"));
                if (json.has("androidSdkPath")) androidSdkPathField.setText(json.getString("androidSdkPath"));
                if (json.has("appiumFarmUrl")) appiumFarmUrlField.setText(json.getString("appiumFarmUrl"));
                if (json.has("targetDevice")) targetDeviceField.setText(json.getString("targetDevice"));
                if (json.has("telegramToken")) telegramTokenField.setText(json.getString("telegramToken"));
                if (json.has("telegramChatId")) telegramChatIdField.setText(json.getString("telegramChatId"));
                if (json.has("confirmationDelay")) confirmationDelayField.setText(json.getString("confirmationDelay"));
                if (json.has("checkInterval")) checkIntervalField.setText(json.getString("checkInterval"));
                if (json.has("appiumCommand")) appiumCommandField.setText(json.getString("appiumCommand"));
                if (json.has("appiumPort")) appiumPortField.setText(json.getString("appiumPort"));
                if (json.has("nodeName")) nodeNameField.setText(json.getString("nodeName"));
                if (json.has("nodeNumber")) nodeNumberField.setText(json.getString("nodeNumber"));
                if (json.has("expectedDevices")) {
                    JSONArray jsonArray = json.getJSONArray("expectedDevices");
                    for (int i = 0; i < jsonArray.length(); i++) {
                        JSONObject deviceJson = jsonArray.getJSONObject(i);
                        Device device = new Device(
                                deviceJson.getString("udid"),
                                deviceJson.getString("sn"),
                                deviceJson.getString("id"),
                                deviceJson.getString("ip")
                        );
                        expectedDevices.put(device.udid, device);
                        expectedDeviceModel.addElement(device.toString());
                    }
                }
                if (json.has("allDevices")) {
                    JSONArray jsonArray = json.getJSONArray("allDevices");
                    for (int i = 0; i < jsonArray.length(); i++) {
                        JSONObject deviceJson = jsonArray.getJSONObject(i);
                        Device device = new Device(
                                deviceJson.getString("udid"),
                                deviceJson.getString("sn"),
                                deviceJson.getString("id"),
                                deviceJson.getString("ip")
                        );
                        allDevices.put(device.udid, device);
                    }
                }
                if (json.has("notifiedMissingDevices")) {
                    JSONArray notifiedArray = json.getJSONArray("notifiedMissingDevices");
                    for (int i = 0; i < notifiedArray.length(); i++) {
                        notifiedMissingDevices.add(notifiedArray.getString(i));
                    }
                }
                if (json.has("lastUpdateId")) {
                    lastUpdateId = json.getInt("lastUpdateId");
                }
                log("Loaded config from " + CONFIG_FILE);
            }
        } catch (Exception e) {
            log("Error loading config: " + e.getMessage());
        }
    }

    private void saveConfig() {
        try {
            JSONObject json = new JSONObject();
            json.put("adbPath", adbPathField.getText().trim());
            json.put("appiumPath", appiumPathField.getText().trim());
            json.put("androidSdkPath", androidSdkPathField.getText().trim());
            json.put("appiumFarmUrl", appiumFarmUrlField.getText().trim());
            json.put("targetDevice", targetDeviceField.getText().trim());
            json.put("telegramToken", telegramTokenField.getText().trim());
            json.put("telegramChatId", telegramChatIdField.getText().trim());
            json.put("confirmationDelay", confirmationDelayField.getText().trim());
            json.put("checkInterval", checkIntervalField.getText().trim());
            json.put("appiumCommand", appiumCommandField.getText().trim());
            json.put("appiumPort", appiumPortField.getText().trim());
            json.put("nodeName", nodeNameField.getText().trim());
            json.put("nodeNumber", nodeNumberField.getText().trim());
            json.put("lastUpdateId", lastUpdateId);

            JSONArray expectedDevicesArray = new JSONArray();
            for (Device device : expectedDevices.values()) {
                JSONObject deviceJson = new JSONObject();
                deviceJson.put("udid", device.udid);
                deviceJson.put("sn", device.sn);
                deviceJson.put("id", device.id);
                deviceJson.put("ip", device.ip);
                expectedDevicesArray.put(deviceJson);
            }
            json.put("expectedDevices", expectedDevicesArray);

            JSONArray allDevicesArray = new JSONArray();
            for (Device device : allDevices.values()) {
                JSONObject deviceJson = new JSONObject();
                deviceJson.put("udid", device.udid);
                deviceJson.put("sn", device.sn);
                deviceJson.put("id", device.id);
                deviceJson.put("ip", device.ip);
                allDevicesArray.put(deviceJson);
            }
            json.put("allDevices", allDevicesArray);

            JSONArray notifiedArray = new JSONArray(notifiedMissingDevices);
            json.put("notifiedMissingDevices", notifiedArray);

            try (FileWriter writer = new FileWriter(CONFIG_FILE)) {
                writer.write(json.toString(2));
            }
            log("Saved config to " + CONFIG_FILE);
        } catch (Exception e) {
            log("Error saving config: " + e.getMessage());
        }
    }

    private long parseTimerField(JTextField field, int defaultValue) {
        try {
            String text = field.getText().trim();
            if (text.isEmpty()) return defaultValue;
            return Integer.parseInt(text);
        } catch (NumberFormatException e) {
            log("Invalid timer value in " + field.getName() + ", using default: " + defaultValue + " min");
            return defaultValue;
        }
    }

    private void sendTelegramMessage(String telegramToken, String chatId, String message) {
        try {
            String encodedMessage = URLEncoder.encode(message, "UTF-8");
            String urlString = "https://api.telegram.org/bot" + telegramToken + "/sendMessage?chat_id=" +
                    chatId + "&text=" + encodedMessage;
            URL url = new URL(urlString);
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(5000);
            int responseCode = conn.getResponseCode();
            if (responseCode != 200) {
                log("Telegram API error: HTTP " + responseCode);
            } else {
                log("Telegram message sent: " + message.split("\n")[0]);
            }
            conn.disconnect();
        } catch (Exception e) {
            log("Error sending Telegram message: " + e.getMessage());
        }
    }

    private void log(String message) {
        String timestampedMessage = new SimpleDateFormat("HH:mm:ss").format(new Date()) + " - " + message;
        SwingUtilities.invokeLater(() -> {
            try {
                logArea.append(timestampedMessage + "\n");
                logArea.setCaretPosition(logArea.getDocument().getLength());
            } catch (Exception e) {
                System.err.println("Error logging to UI: " + e.getMessage());
                System.err.println("Message was: " + timestampedMessage);
            }
        });
        System.out.println(timestampedMessage);
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            ADBChecker checker = new ADBChecker();
            checker.setVisible(true);
        });
    }
}