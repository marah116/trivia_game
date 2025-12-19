package application;


import java.net.InetAddress;
import java.util.Objects;

public class ClientInfo {
	private InetAddress ipAddress;
	private int portNumber;
	private String playerName;
	private long lastResponseTime;

	public ClientInfo(InetAddress ipAddress, int portNumber, String playerName) {
		this.ipAddress = ipAddress;
		this.portNumber = portNumber;
		this.playerName = playerName;
		this.lastResponseTime = System.currentTimeMillis();
	}

	public InetAddress getIpAddress() {
		return ipAddress;
	}

	public int getPortNumber() {
		return portNumber;
	}

	public String getPlayerName() {
		return playerName;
	}

	public long getLastResponseTime() {
		return lastResponseTime;
	}

	public void updateLastResponseTime() {
		this.lastResponseTime = System.currentTimeMillis();
	}

	@Override
	public String toString() {
		return playerName + " (" + ipAddress.getHostAddress() + ":" + portNumber + ")";
	}

	@Override
	public boolean equals(Object o) {
		if (this == o)
			return true;
		if (o == null || getClass() != o.getClass())
			return false;
		ClientInfo that = (ClientInfo) o;
		return portNumber == that.portNumber && Objects.equals(ipAddress, that.ipAddress);
	}

	@Override
	public int hashCode() {
		return Objects.hash(ipAddress, portNumber);
	}
}
