package selective_repeat;

import java.net.*;

public class SR_UDP_Client {

    static final int WINDOW = 8;        // Fenstergröße N
    static final int TOTAL_PINGS = 30;        // Anzahl Pings
    static final long TIMEOUT = 500;    // ms
    static final int MAX_RETRIES = 3;

    public static void main(String[] args) throws Exception {
        InetAddress server = InetAddress.getByName("localhost");
        int port = 5000;

        DatagramSocket socket = new DatagramSocket();
        socket.setSoTimeout(50); // kurz warten, dann Timeouts prüfen

        long[] sendTime = new long[TOTAL_PINGS];
        int[] retries = new int[TOTAL_PINGS];
        boolean[] done = new boolean[TOTAL_PINGS]; // bestätigt oder aufgegeben

        int base = 0;     // ältester unbestätigter Ping
        int nextSeq = 0;  // nächster neuer Ping
        int received = 0, lost = 0, rttCount = 0;
        long rttSum = 0;
        long start = System.currentTimeMillis();
        byte[] buf = new byte[1024];

        while (base < TOTAL_PINGS) {

            // 1. Senden, solange das Fenster Platz hat
            while (nextSeq < TOTAL_PINGS && nextSeq < base + WINDOW) {
                send(socket, server, port, nextSeq);
                sendTime[nextSeq] = System.currentTimeMillis();
                nextSeq++;
            }

            // 2. Auf einen Pong warten (max. 50 ms)
            try {
                DatagramPacket in = new DatagramPacket(buf, buf.length);
                socket.receive(in);
                String msg = new String(in.getData(), 0, in.getLength());

                if (msg.startsWith("PONG;")) {
                    int seq = Integer.parseInt(msg.substring(5));
                    if (seq >= base && seq < nextSeq && !done[seq]) {
                        done[seq] = true;
                        received++;
                        if (retries[seq] == 0) { // RTT nur ohne Wiederholung messen
                            long rtt = System.currentTimeMillis() - sendTime[seq];
                            rttSum += rtt;
                            rttCount++;
                            System.out.println("PONG " + seq + ", RTT = " + rtt + " ms");
                        } else {
                            System.out.println("PONG " + seq + " (nach Wiederholung)");
                        }
                    }
                }
            } catch (SocketTimeoutException e) {
                // nichts empfangen, weiter zur Timeout-Prüfung
            }

            // 3. Timeouts prüfen: nur betroffene Pings neu senden
            long now = System.currentTimeMillis();
            for (int i = base; i < nextSeq; i++) {
                if (!done[i] && now - sendTime[i] > TIMEOUT) {
                    if (retries[i] >= MAX_RETRIES) {
                        System.out.println("PING " + i + " endgültig verloren");
                        done[i] = true;
                        lost++;
                    } else {
                        retries[i]++;
                        System.out.println("Timeout, sende PING " + i + " erneut");
                        send(socket, server, port, i);
                        sendTime[i] = now;
                    }
                }
            }

            // 4. Fenster verschieben
            while (base < TOTAL_PINGS && done[base]) {
                base++;
            }
        }

        long total = System.currentTimeMillis() - start;
        socket.close();

        System.out.println("\n--- Statistik ---");
        System.out.println("Empfangen: " + received + ", verloren: " + lost);
        if (rttCount > 0) {
            System.out.println("Durchschnittliche RTT: " + (rttSum / rttCount) + " ms");
        }
        System.out.println("Gesamtdauer: " + total + " ms");
    }

    static void send(DatagramSocket socket, InetAddress addr, int port, int seq)
            throws Exception {
        byte[] data = ("PING;" + seq).getBytes();
        socket.send(new DatagramPacket(data, data.length, addr, port));
        System.out.println("Gesendet: PING " + seq);
    }
}
