package br.com.ailton.celtadash;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** Conecta no ELM327 (Bluetooth clássico/SPP) e lê os dados em laço, reconectando se cair. */
final class ObdClient extends Thread {
    interface Listener {
        void onStatus(String text);
        void onData(Integer rpm, Integer speed, Integer coolant, String volts);
    }

    private static final UUID SPP = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");

    private final BluetoothDevice device;
    private final Listener listener;
    private volatile boolean running = true;
    private volatile BluetoothSocket socket;

    ObdClient(BluetoothDevice device, Listener listener) {
        this.device = device;
        this.listener = listener;
    }

    void shutdown() {
        running = false;
        interrupt();
        close();
    }

    @Override
    public void run() {
        while (running) {
            try {
                connect();
                poll();
            } catch (IOException e) {
                if (running) listener.onStatus("Falha: " + e.getMessage() + " (tentando de novo)");
            } finally {
                close();
            }
            try {
                Thread.sleep(3000);
            } catch (InterruptedException e) {
                return;
            }
        }
    }

    private void connect() throws IOException {
        listener.onStatus("Conectando em " + device.getName() + "...");
        BluetoothAdapter.getDefaultAdapter().cancelDiscovery();
        try {
            socket = device.createRfcommSocketToServiceRecord(SPP);
            socket.connect();
        } catch (IOException first) {
            // Alguns adaptadores baratos só aceitam a conexão sem autenticação.
            close();
            if (!running) throw first;
            socket = device.createInsecureRfcommSocketToServiceRecord(SPP);
            socket.connect();
        }
    }

    private void poll() throws IOException {
        send("ATZ", 5000);    // reinicia o adaptador
        send("ATE0", 2000);   // sem eco
        send("ATL0", 2000);   // sem line feed
        send("ATH0", 2000);   // sem cabeçalhos
        send("ATSP0", 2000);  // protocolo automático

        listener.onStatus("Procurando a central (ligue a ignição)...");
        String first = send("0100", 15000);
        if (ObdParser.data(first, "00", 4) == null) {
            throw new IOException("central não respondeu: " + first.trim());
        }

        int cycle = 0;
        int misses = 0;
        Integer coolant = null;
        String volts = null;
        while (running) {
            Integer rpm = ObdParser.rpm(send("010C", 3000));
            Integer speed = ObdParser.speed(send("010D", 3000));
            // Temperatura e bateria mudam devagar: lê só de vez em quando.
            if (cycle++ % 10 == 0) {
                coolant = ObdParser.coolant(send("0105", 3000));
                volts = send("ATRV", 2000).trim();
            }
            misses = (rpm == null && speed == null) ? misses + 1 : 0;
            if (misses >= 5) throw new IOException("sem dados da central");
            listener.onStatus("Conectado");
            listener.onData(rpm, speed, coolant, volts);
        }
    }

    /** Envia um comando e lê até o prompt '>' do ELM327. */
    private String send(String command, long timeoutMs) throws IOException {
        BluetoothSocket s = socket;
        if (s == null) throw new IOException("desconectado");
        InputStream in = s.getInputStream();
        OutputStream out = s.getOutputStream();
        while (in.available() > 0) in.read();
        out.write((command + "\r").getBytes(StandardCharsets.US_ASCII));
        out.flush();

        StringBuilder reply = new StringBuilder();
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (running && System.currentTimeMillis() < deadline) {
            if (in.available() > 0) {
                int c = in.read();
                if (c == '>') return reply.toString();
                if (c < 0) throw new IOException("conexão encerrada");
                reply.append((char) c);
            } else {
                try {
                    Thread.sleep(5);
                } catch (InterruptedException e) {
                    throw new IOException("interrompido");
                }
            }
        }
        throw new IOException("sem resposta para " + command);
    }

    private void close() {
        BluetoothSocket s = socket;
        socket = null;
        if (s == null) return;
        try {
            s.close();
        } catch (IOException ignored) {
        }
    }
}
