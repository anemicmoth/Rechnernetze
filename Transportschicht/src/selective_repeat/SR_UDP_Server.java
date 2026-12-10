package selective_repeat;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;

public class SR_UDP_Server {
    static final int PORT = 5000;
    static final int WINDOW = 8;            // muss zum Client passen
    static final double LOSS_RATE = 0.1;    // simulierte Verlustrate zum Testen (0 = aus)

    public static void main(String[] args) throws Exception {
        DatagramSocket socket = new DatagramSocket(PORT);
        Random random = new Random();
        Set<Integer> buffer = new HashSet<>(); // gepufferte, noch nicht ausgelieferte Pings
        int rcvBase = 0;                        // erwartete Sequenznummer

        System.out.println("Server läuft auf Port " + PORT);
        byte[] buf = new byte[1024];

        while (true) {
            DatagramPacket in = new DatagramPacket(buf, buf.length);
            socket.receive(in);
            String msg = new String(in.getData(), 0, in.getLength(), StandardCharsets.UTF_8);
            String[] parts = msg.split(";");
            if (parts.length != 2 || !parts[0].equals("PING")) continue;

            // Verlust des eingehenden Pings simulieren
            if (random.nextDouble() < LOSS_RATE) {
                System.out.println("  [Simuliert verloren] " + msg);
                continue;
            }

            int seq = Integer.parseInt(parts[1]);

            if (seq >= rcvBase && seq < rcvBase + WINDOW) {
                // Ping liegt im Empfangsfenster: bestätigen und puffern
                sendPong(socket, seq, in.getAddress(), in.getPort(), random);
                buffer.add(seq);
                // In Reihenfolge ausliefern und Fenster verschieben
                while (buffer.remove(rcvBase)) {
                    System.out.println("Ausgeliefert: PING " + rcvBase);
                    rcvBase++;
                }
            } else if (seq >= rcvBase - WINDOW && seq < rcvBase) {
                // Duplikat: Pong ging vermutlich verloren, erneut bestätigen
                System.out.println("Duplikat PING " + seq + ", sende Pong erneut");
                sendPong(socket, seq, in.getAddress(), in.getPort(), random);
            }
            // sonst: ignorieren
        }
    }

    private static void sendPong(DatagramSocket socket, int seq, InetAddress addr,
                                 int port, Random random) throws Exception {
        // Verlust des ausgehenden Pongs simulieren
        if (random.nextDouble() < LOSS_RATE) {
            System.out.println("  [Simuliert verloren] PONG " + seq);
            return;
        }
        byte[] data = ("PONG;" + seq).getBytes(StandardCharsets.UTF_8);
        socket.send(new DatagramPacket(data, data.length, addr, port));
    }
}
