package selective_repeat;

import java.net.*;
import java.util.Random;

public class SR_UDP_Server {

    static final int PORT = 5000;
    static final double LOSS_RATE = 0.1; // simulierter Paketverlust (0 = aus)

    public static void main(String[] args) throws Exception {
        DatagramSocket socket = new DatagramSocket(PORT);
        Random random = new Random();
        byte[] buf = new byte[1024];
        System.out.println("Server läuft auf Port " + PORT);

        while (true) {
            DatagramPacket in = new DatagramPacket(buf, buf.length);
            socket.receive(in);
            String msg = new String(in.getData(), 0, in.getLength());

            if (!msg.startsWith("PING;")) continue;

            // Verlust simulieren
            if (random.nextDouble() < LOSS_RATE) {
                System.out.println("Verworfen: " + msg);
                continue;
            }

            String seq = msg.substring(5);
            byte[] reply = ("PONG;" + seq).getBytes();
            socket.send(new DatagramPacket(reply, reply.length,
                    in.getAddress(), in.getPort()));
            System.out.println("Beantwortet: " + msg);
        }
    }
}
