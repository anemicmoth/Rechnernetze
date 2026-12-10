package selective_repeat;

import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;

public class SR_UDP_Client {

    static final int WINDOW = 8;          // Fenstergröße N
    static final int TOTAL_PINGS = 50;    // Anzahl der Pings
    static final long TIMEOUT_MS = 500;   // Timeout pro Ping
    static final int MAX_RETRIES = 5;     // maximale Wiederholungen

    private final DatagramSocket socket;
    private final InetAddress serverAddr;
    private final int serverPort;

    private final ScheduledExecutorService timerService = Executors.newScheduledThreadPool(1);
    private final ScheduledFuture<?>[] timers = new ScheduledFuture<?>[TOTAL_PINGS];
    private final long[] sendTimes = new long[TOTAL_PINGS];
    private final int[] retries = new int[TOTAL_PINGS];
    private final boolean[] done = new boolean[TOTAL_PINGS]; // bestätigt oder aufgegeben

    private final Object lock = new Object();
    private int base = 0;      // ältester unbestätigter Ping
    private int nextSeq = 0;   // nächster zu sendender Ping

    private int received = 0, lost = 0;
    private long rttSum = 0;
    private int rttCount = 0;

    public SR_UDP_Client(String host, int port) throws Exception {
        this.socket = new DatagramSocket();
        this.serverAddr = InetAddress.getByName(host);
        this.serverPort = port;
    }

    public void run() throws Exception {
        Thread receiver = new Thread(this::receiveLoop);
        receiver.setDaemon(true);
        receiver.start();

        long start = System.nanoTime();

        // Senden, solange Platz im Fenster ist
        while (true) {
            int seq;
            synchronized (lock) {
                while (nextSeq < TOTAL_PINGS && nextSeq >= base + WINDOW) {
                    lock.wait();   // Fenster voll: warten
                }
                if (nextSeq >= TOTAL_PINGS) break;
                seq = nextSeq++;
                sendTimes[seq] = System.nanoTime();
            }
            sendPing(seq);
        }

        // Warten, bis alle Pings bestätigt oder aufgegeben sind
        synchronized (lock) {
            while (base < TOTAL_PINGS) lock.wait();
        }

        long totalMs = (System.nanoTime() - start) / 1_000_000;
        timerService.shutdownNow();
        socket.close();

        System.out.println("\n--- Statistik ---");
        System.out.println("Gesendet: " + TOTAL_PINGS + ", empfangen: " + received + ", verloren: " + lost);
        if (rttCount > 0)
            System.out.printf("Durchschnittliche RTT: %.2f ms%n", rttSum / (double) rttCount / 1_000_000);
        System.out.println("Gesamtdauer: " + totalMs + " ms");
    }

    private void sendPing(int seq) {
        try {
            byte[] data = ("PING;" + seq).getBytes(StandardCharsets.UTF_8);
            socket.send(new DatagramPacket(data, data.length, serverAddr, serverPort));
            System.out.println("Gesendet: PING " + seq + (retries[seq] > 0 ? " (Wdh. " + retries[seq] + ")" : ""));
        } catch (Exception e) {
            if (!socket.isClosed()) e.printStackTrace();
        }
        // eigener Timer pro Ping (Selective Repeat)
        synchronized (lock) {
            if (!done[seq]) {
                timers[seq] = timerService.schedule(() -> onTimeout(seq), TIMEOUT_MS, TimeUnit.MILLISECONDS);
            }
        }
    }

    private void onTimeout(int seq) {
        synchronized (lock) {
            if (done[seq]) return;
            if (retries[seq] >= MAX_RETRIES) {
                System.out.println("PING " + seq + " endgültig verloren");
                done[seq] = true;
                lost++;
                slideWindow();
                return;
            }
            retries[seq]++;
        }
        sendPing(seq);  // nur diesen Ping erneut senden
    }

    private void receiveLoop() {
        byte[] buf = new byte[1024];
        while (!socket.isClosed()) {
            try {
                DatagramPacket in = new DatagramPacket(buf, buf.length);
                socket.receive(in);
                String[] parts = new String(in.getData(), 0, in.getLength(),
                        StandardCharsets.UTF_8).split(";");
                if (parts.length != 2 || !parts[0].equals("PONG")) continue;
                int seq = Integer.parseInt(parts[1]);

                synchronized (lock) {
                    // nur Pongs im aktuellen Fenster berücksichtigen
                    if (seq < base || seq >= base + WINDOW || seq >= TOTAL_PINGS || done[seq]) continue;
                    done[seq] = true;
                    if (timers[seq] != null) timers[seq].cancel(false);
                    received++;

                    if (retries[seq] == 0) { // Karn-Algorithmus
                        long rtt = System.nanoTime() - sendTimes[seq];
                        rttSum += rtt;
                        rttCount++;
                        System.out.printf("PONG %d, RTT = %.2f ms%n", seq, rtt / 1_000_000.0);
                    } else {
                        System.out.println("PONG " + seq + " (nach Wiederholung, keine RTT-Messung)");
                    }
                    slideWindow();
                }
            } catch (Exception e) {
                if (!socket.isClosed()) e.printStackTrace();
            }
        }
    }

    // Fenster über alle abgeschlossenen Pings schieben (Aufruf nur mit lock)
    private void slideWindow() {
        while (base < TOTAL_PINGS && done[base]) base++;
        lock.notifyAll();
    }

    public static void main(String[] args) throws Exception {
        String host = args.length > 0 ? args[0] : "localhost";
        int port = args.length > 1 ? Integer.parseInt(args[1]) : 5000;
        new SR_UDP_Client(host, port).run();
    }
}
