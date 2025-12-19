package application;


import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.SocketTimeoutException;
import java.util.*;

public class TriviaServer {
    private static final int PORT = 5689;
    private static final int MIN_PLAYERS = 2;
    private static final int QUESTION_DELAY_MS = 60000;
    private static final int ANSWER_DELAY_MS = 90000;

    private DatagramSocket socket;
    private List<ClientInfo> clients;
    private Map<ClientInfo, Integer> scores;
    private List<String> questions;
    private boolean isRoundActive = false;

    public TriviaServer() throws IOException {
        socket = new DatagramSocket(PORT);
        socket.setSoTimeout(ANSWER_DELAY_MS);
        clients = new ArrayList<>();
        scores = new HashMap<>();

        questions = Arrays.asList(
                "What is the capital of France? A) Paris B) Berlin C) Madrid D) Rome",
                "Which planet is known as the Red Planet? A) Earth B) Mars C) Jupiter D) Venus",
                "What is the largest ocean on Earth? A) Atlantic B) Pacific C) Indian D) Arctic"
        );

        System.out.println("TriviaServer started on port " + PORT);
    }

    public void start() {
        while (true) {
            try {
                byte[] buffer = new byte[1024];
                DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
                socket.receive(packet);

                String message = new String(packet.getData(), 0, packet.getLength());
                InetAddress clientAddress = packet.getAddress();
                int clientPort = packet.getPort();

                String[] parts = message.split(":", 2);
                String command = parts[0];

                if (command.equals("JOIN_GAME") && parts.length > 1) {
                    handleJoinGame(clientAddress, clientPort, parts[1]);
                } else if (command.equals("FINISH_GAME")) {
                    handleFinishGame(clientAddress, clientPort);
                    if (clients.isEmpty()) {
                        System.out.println("All players have left. Shutting down server.");
                        socket.close();
                        break;
                    }
                } else {
                    handleAnswer(clientAddress, clientPort, message);
                }

                if (clients.size() >= MIN_PLAYERS && !isRoundActive) {
                    startRound();
                }
            } catch (SocketTimeoutException e) {
                System.out.println("Socket timed out, continuing to listen...");
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
    }

    private void handleJoinGame(InetAddress address, int port, String playerName) {
        ClientInfo client = new ClientInfo(address, port, playerName);
        if (!clients.contains(client)) {
            clients.add(client);
            scores.put(client, 0);

            System.out.println("New client joined: " + playerName + " from " + address.getHostAddress() + ":" + port);
            sendMessage("Welcome to the Trivia Game, " + playerName + "!", address, port);
            sendMessageToAll("Player " + playerName + " has joined the game.\n");

            updatePlayersListForAll();
        }
    }

    private void handleFinishGame(InetAddress address, int port) {
        ClientInfo client = getClient(address, port);
        if (client != null) {
            clients.remove(client);
            scores.remove(client);
            System.out.println("Client finished the game: " + client.getPlayerName());

            sendFinalResults(client);
            sendMessageToAll("Player " + client.getPlayerName() + " has left the game.");

            updatePlayersListForAll();

            if (clients.size() < MIN_PLAYERS) {
                isRoundActive = false;
                sendMessageToAll("Not enough players to continue. Waiting for more players to join.");
            }
        }
    }

    private void updatePlayersListForAll() {
        StringBuilder playersListMessage = new StringBuilder("UPDATE_PLAYERS_LIST:");
        for (ClientInfo client : clients) {
            playersListMessage.append(client.getPlayerName()).append(",");
        }

        if (playersListMessage.length() > 19) {
            playersListMessage.setLength(playersListMessage.length() - 1);
        }

        sendMessageToAll(playersListMessage.toString());
    }

    private void handleAnswer(InetAddress address, int port, String answer) {
        ClientInfo client = getClient(address, port);
        if (client != null) {
            System.out.println("Answer from " + client.getPlayerName() + ": " + answer);
        }
    }

    private void startRound() {
        if (clients.size() < MIN_PLAYERS) {
            System.out.println("Not enough players to start the round.");
            sendMessageToAll("Not enough players to start the round.\n");
            return;
        }

        isRoundActive = true;
        sendMessageToAll("Round is starting...\n");

        List<String> selectedQuestions = new ArrayList<>(questions);
        Collections.shuffle(selectedQuestions);
        selectedQuestions = selectedQuestions.subList(0, Math.min(3, selectedQuestions.size()));

        for (String question : selectedQuestions) {
            if (clients.size() < MIN_PLAYERS) {
                sendMessageToAll("Not enough players to continue. Waiting for more players to join.\n");
                isRoundActive = false;
                return;
            }

            String[] parts = question.split("\\?");
            String questionText = parts[0] + "?";
            String correctAnswer = parts[1].trim().substring(0, 1).toUpperCase();

            sendMessageToAll("Question: " + questionText + "\nOptions: " + parts[1].trim() + "\n");
            System.out.println("Question: " + questionText);
            try {
                Thread.sleep(QUESTION_DELAY_MS);
            } catch (InterruptedException e) {
                e.printStackTrace();
            }

            waitForAnswers(correctAnswer);
        }

        announceWinner();
        sendFinalResultsToAll();
        isRoundActive = false;
    }

    private void waitForAnswers(String correctAnswer) {
        Map<ClientInfo, Long> responseTimes = new HashMap<>();
        Set<ClientInfo> correctResponders = new HashSet<>();

        long startTime = System.currentTimeMillis();
        long endTime = startTime + ANSWER_DELAY_MS;

        while (System.currentTimeMillis() < endTime) {
            try {
                byte[] buffer = new byte[1024];
                DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
                socket.setSoTimeout((int) (endTime - System.currentTimeMillis()));
                socket.receive(packet);

                String message = new String(packet.getData(), 0, packet.getLength());
                InetAddress clientAddress = packet.getAddress();
                int clientPort = packet.getPort();

                ClientInfo client = getClient(clientAddress, clientPort);
                if (client != null && !responseTimes.containsKey(client)) {
                    if (message.equalsIgnoreCase(correctAnswer)) {
                        long responseTime = System.currentTimeMillis() - startTime;
                        responseTimes.put(client, responseTime);
                        correctResponders.add(client);
                        System.out.println("Correct answer from " + client.getPlayerName() + " in " + responseTime + "ms");
                    } else {
                        System.out.println("Incorrect answer from " + client.getPlayerName());
                    }
                }

            } catch (SocketTimeoutException e) {
                System.out.println("Waiting for answers timed out.");
            } catch (IOException e) {
                e.printStackTrace();
            }
        }

        List<Map.Entry<ClientInfo, Long>> sortedResponses = new ArrayList<>(responseTimes.entrySet());
        sortedResponses.sort(Map.Entry.comparingByValue());

        for (ClientInfo client : correctResponders) {
            scores.put(client, scores.get(client) + 1);
        }

        if (!sortedResponses.isEmpty()) {
            ClientInfo fastestResponder = sortedResponses.get(0).getKey();
            scores.put(fastestResponder, scores.get(fastestResponder) + 1);
            System.out.println("Fastest responder " + fastestResponder.getPlayerName() + " gets an extra point.");
        }
    }

    private void announceWinner() {
        ClientInfo winner = null;
        int highestScore = -1;
        boolean isTie = false;

        for (Map.Entry<ClientInfo, Integer> entry : scores.entrySet()) {
            if (entry.getValue() > highestScore) {
                highestScore = entry.getValue();
                winner = entry.getKey();
                isTie = false;
            } else if (entry.getValue() == highestScore) {
                isTie = true;
            }
        }

        if (highestScore == 0 || isTie) {
            sendMessageToAll("It's a tie! No winner for this round.\n");
        } else if (winner != null) {
            sendMessageToAll("The winner is " + winner.getPlayerName() + " with a score of " + highestScore + "!\n");
        } else {
            sendMessageToAll("No winner for this round.\n");
        }
    }

    private void sendFinalResults(ClientInfo client) {
        StringBuilder results = new StringBuilder();
        results.append("Final Results:\n");
        for (Map.Entry<ClientInfo, Integer> entry : scores.entrySet()) {
            results.append(entry.getKey().getPlayerName())
                    .append(": ")
                    .append(entry.getValue())
                    .append(" points\n");
        }

        sendMessage(results.toString(), client.getIpAddress(), client.getPortNumber());
    }

    private void sendFinalResultsToAll() {
        for (ClientInfo client : clients) {
            sendFinalResults(client);
        }
    }

    private ClientInfo getClient(InetAddress address, int port) {
        for (ClientInfo client : clients) {
            if (client.getIpAddress().equals(address) && client.getPortNumber() == port) {
                return client;
            }
        }
        return null;
    }

    private void sendMessage(String message, InetAddress address, int port) {
        try {
            byte[] data = message.getBytes();
            DatagramPacket packet = new DatagramPacket(data, data.length, address, port);
            socket.send(packet);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private void sendMessageToAll(String message) {
        for (ClientInfo client : clients) {
            sendMessage(message, client.getIpAddress(), client.getPortNumber());
        }
    }

    public static void main(String[] args) {
        try {
            TriviaServer server = new TriviaServer();
            server.start();
        } catch (IOException e) {
            e.printStackTrace();
        }
    }
}
