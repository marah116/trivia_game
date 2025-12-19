package application;


import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ListView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.stage.Stage;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;

public class TriviaClientController {
    private DatagramSocket socket;
    private InetAddress serverAddress;
    private int serverPort;
    private boolean isGameJoined = false;

    @FXML
    private TextArea messagesArea;

    @FXML
    private TextArea leaderboardArea;

    @FXML
    private TextField inputField;

    @FXML
    private TextField playerNameField;

    @FXML
    private Button joinGameButton;

    @FXML
    private Button finishGameButton;

    @FXML
    private ListView<String> playersListView;

    private ObservableList<String> playersList;

    public void initialize(DatagramSocket socket, InetAddress serverAddress, int serverPort) {
        this.socket = socket;
        this.serverAddress = serverAddress;
        this.serverPort = serverPort;
        this.playersList = FXCollections.observableArrayList();
        playersListView.setItems(playersList);
        finishGameButton.setDisable(true);
        listenToServer();
    }

    @FXML
    public void joinGame() {
        if (!isGameJoined) {
            String playerName = playerNameField.getText().trim();
            if (playerName.isEmpty()) {
                messagesArea.appendText("Please enter your name before joining.\n");
                return;
            }

            try {
                String joinMessage = "JOIN_GAME:" + playerName;
                byte[] data = joinMessage.getBytes();
                DatagramPacket packet = new DatagramPacket(data, data.length, serverAddress, serverPort);
                socket.send(packet);

                Platform.runLater(() -> {
                    messagesArea.appendText("You have joined the game as " + playerName + ".\n\n");
                    joinGameButton.setDisable(true);
                    finishGameButton.setDisable(false);
                    isGameJoined = true;
                });
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
    }

    @FXML
    public void sendMessage() {
        String message = inputField.getText().trim();
        if (!message.isEmpty() && isGameJoined) {
            try {
                byte[] data = message.getBytes();
                DatagramPacket packet = new DatagramPacket(data, data.length, serverAddress, serverPort);
                socket.send(packet);

                Platform.runLater(() -> {
                    messagesArea.appendText("You: " + message + "\n");
                    inputField.clear();
                });
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
    }

    @FXML
    public void finishGame() {
        try {
            String finishMessage = "FINISH_GAME";
            byte[] data = finishMessage.getBytes();
            DatagramPacket packet = new DatagramPacket(data, data.length, serverAddress, serverPort);
            socket.send(packet);

            Platform.runLater(() -> {
                messagesArea.appendText("You have finished the game. Waiting for results...\n\n");
                finishGameButton.setDisable(true);
                joinGameButton.setDisable(true);
                inputField.setDisable(true);
                closeWindow();
            });
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private void closeWindow() {
        Stage stage = (Stage) messagesArea.getScene().getWindow();
        stage.close();
    }

    private void listenToServer() {
        Thread listenerThread = new Thread(() -> {
            try {
                byte[] buffer = new byte[1024];
                while (true) {
                    DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
                    socket.receive(packet);
                    String message = new String(packet.getData(), 0, packet.getLength());

                    Platform.runLater(() -> {
                        if (message.startsWith("Final Results:")) {
                            leaderboardArea.clear();
                            leaderboardArea.appendText(message + "\n\n");
                        } else if (message.startsWith("Player ") && message.endsWith(" has joined the game.")) {
                            String playerName = message.split(" ")[1];
                            if (!playersList.contains(playerName)) {
                                playersList.add(playerName);
                            }
                            messagesArea.appendText("Server: " + message + "\n\n");
                        } else if (message.startsWith("Player ") && message.endsWith(" has left the game.")) {
                            String playerName = message.split(" ")[1];
                            playersList.remove(playerName);
                            messagesArea.appendText("Server: " + message + "\n\n");
                            messagesArea.appendText("Notification: Player " + playerName + " has left the game.\n\n");
                        } else if (message.startsWith("UPDATE_PLAYERS_LIST:")) {
                            playersList.clear();
                            String[] players = message.substring(19).split(",");
                            playersList.addAll(players);
                        } else if (message.startsWith("The winner is") || message.startsWith("It's a tie!")) {
                            leaderboardArea.appendText(message + "\n\n");
                        } else {
                            messagesArea.appendText("Server: " + message + "\n\n");
                        }
                    });
                }
            } catch (IOException e) {
                e.printStackTrace();
            }
        });
        listenerThread.setDaemon(true);
        listenerThread.start();
    }
}
