import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalTime;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.LinkedBlockingQueue;

/**
 * A still-image (PTP) camera on a USB cable for an Android emulator, so that SCAI meets Android's own USB code:
 *
 *   SCAI → Android's USB host → the emulator's kernel (vhci-hcd) → USB/IP → this program → PTP/IP → the simulated Sony camera
 *
 * Every USB container is handed on to the simulated camera (SimulatorServer in the unit tests), and its answer comes back.
 * This is a simulation. It shows how SCAI and Android work together, never how a real camera behaves.
 *
 *   java [-Dmtp=1] tools/emulator/UsbCamera.java [port for the emulator, 3240] [port of the simulated camera, 15740]
 *        [high|super] [model, ILME-FX30] [folder for switches, .]
 *
 * -Dmtp=1 shows the memory card instead of the remote control (USB mode "MTP"): Sony's own operations are left out of the description.
 * Switches: a file with one of these names in the folder makes a fault happen once and is deleted then.
 *   hang   the next answer comes 12 seconds late
 *   stall  the next bulk read fails
 *   nozlp  no empty packet after data that fills whole packets, until "zlp"
 */
public class UsbCamera {
    private static final int BULK_IN = 1, BULK_OUT = 2, INTERRUPT_IN = 3;
    private static final int EPIPE = -32, ECONNRESET = -104;
    /** Operations that send data to the camera: SDIO set and control, SendObjectInfo, SendObject, SetDevicePropValue. */
    private static final Set<Integer> SENDS_DATA = Set.of(0x9205, 0x9207, 0x100C, 0x100D, 0x1016);

    /** A read that the phone's kernel is waiting for. */
    private record Read(int number, int length) {}
    private static final class Transfer { byte[] bytes; int sent; Transfer(byte[] bytes) { this.bytes = bytes; } }

    private final Socket phone;
    private final DataInputStream in;
    private final DataOutputStream out;
    private final int cameraPort, packet;
    private final boolean superSpeed;
    private final String model;
    private final Path switches;

    private final ArrayDeque<Read> reads = new ArrayDeque<>(), eventReads = new ArrayDeque<>();
    private final ArrayDeque<Transfer> toPhone = new ArrayDeque<>();
    private final ArrayDeque<byte[]> events = new ArrayDeque<>();
    private final LinkedBlockingQueue<byte[]> fromPhone = new LinkedBlockingQueue<>();
    private byte[] unfinished = new byte[0];

    private Socket command, event;
    private DataInputStream answers;
    private DataOutputStream orders;
    private volatile boolean open = true, emptyPackets = true, hang, stall;
    private long bytesRead, transfers, cancelled, cancelRequests, resets;
    private int largestRead;

    private UsbCamera(Socket phone, int cameraPort, boolean superSpeed, String model, Path switches) throws IOException {
        this.phone = phone;
        phone.setTcpNoDelay(true);
        in = new DataInputStream(new BufferedInputStream(phone.getInputStream(), 1 << 20));
        out = new DataOutputStream(new BufferedOutputStream(phone.getOutputStream(), 1 << 20));
        this.cameraPort = cameraPort;
        this.superSpeed = superSpeed;
        packet = superSpeed ? 1024 : 512;
        this.model = model;
        this.switches = switches;
    }

    public static void main(String[] a) throws Exception {
        int port = a.length > 0 ? Integer.parseInt(a[0]) : 3240, camera = a.length > 1 ? Integer.parseInt(a[1]) : 15740;
        boolean superSpeed = a.length > 2 && a[2].equals("super");
        String model = a.length > 3 ? a[3] : "ILME-FX30";
        Path switches = Path.of(a.length > 4 ? a[4] : ".");
        try (ServerSocket server = new ServerSocket(port)) {
            say("USB CAMERA READY on " + port + ", " + (superSpeed ? "SuperSpeed" : "High Speed") + ", simulated camera at " + camera);
            while (true) {
                UsbCamera c = new UsbCamera(server.accept(), camera, superSpeed, model, switches);
                say("plugged in");
                try { c.run(); }
                catch (EOFException | SocketException e) { say("unplugged"); }
                catch (Exception e) { say("ended: " + e); }
                finally { c.close(); }
            }
        }
    }

    private static void say(String s) { System.out.println(LocalTime.now().withNano(0) + " " + s); }

    private static void inBackground(Runnable r) { Thread t = new Thread(r); t.setDaemon(true); t.start(); }

    private void close() {
        open = false;
        for (Closeable c : new Closeable[]{phone, command, event}) try { if (c != null) c.close(); } catch (IOException ignored) { }
        fromPhone.add(new byte[0]); // ends the thread that talks to the camera
    }

    // ------------------------------------------------------------------------------------------------ the cable (USB/IP)

    private void run() throws Exception {
        inBackground(this::talkToCamera);
        inBackground(this::watch);
        byte[] head = new byte[48];
        while (true) {
            in.readFully(head);
            ByteBuffer b = ByteBuffer.wrap(head);
            int kind = b.getInt(), number = b.getInt();
            b.getInt(); // device
            boolean read = b.getInt() == 1;
            int endpoint = b.getInt();
            if (kind == 2) { cancel(number, b.getInt()); continue; }
            if (kind != 1) throw new IOException("unknown USB/IP command " + kind);
            b.getInt(); // flags
            int length = b.getInt();
            byte[] data = new byte[!read && length > 0 ? length : 0];
            in.readFully(data);
            transfers++;
            if (endpoint == 0) control(number, Arrays.copyOfRange(head, 40, 48), length);
            else if (endpoint == BULK_OUT && !read) { reply(number, 0, null, 0, length); receive(data); }
            else if (endpoint == BULK_IN) synchronized (this) { largestRead = Math.max(largestRead, length); reads.add(new Read(number, length)); answerReads(); }
            else if (endpoint == INTERRUPT_IN) synchronized (this) { eventReads.add(new Read(number, length)); answerEventReads(); }
            else reply(number, EPIPE, null, 0, 0);
        }
    }

    private void reply(int number, int status, byte[] bytes, int from, int length) throws IOException {
        synchronized (out) {
            out.writeInt(3);
            out.writeInt(number);
            for (int i = 0; i < 3; i++) out.writeInt(0);
            out.writeInt(status);
            out.writeInt(length);
            for (int i = 0; i < 3; i++) out.writeInt(0);
            out.writeLong(0);
            if (bytes != null && length > 0) out.write(bytes, from, length);
            out.flush();
        }
    }

    private void cancel(int number, int target) throws IOException {
        boolean found;
        synchronized (this) { found = reads.removeIf(r -> r.number == target) | eventReads.removeIf(r -> r.number == target); }
        cancelled++;
        synchronized (out) {
            out.writeInt(4);
            out.writeInt(number);
            for (int i = 0; i < 3; i++) out.writeInt(0);
            out.writeInt(found ? ECONNRESET : 0);
            out.write(new byte[24]);
            out.flush();
        }
    }

    /** A read ends when its buffer is full, at a short packet, or at the empty packet after a transfer that fills whole packets. */
    private void answerReads() throws IOException {
        while (!reads.isEmpty() && (stall || !toPhone.isEmpty())) {
            Read r = reads.poll();
            if (stall) { stall = false; reply(r.number, EPIPE, null, 0, 0); continue; }
            Transfer t = toPhone.peek();
            byte[] bytes = t.bytes;
            int from = t.sent, n = Math.min(r.length, bytes.length - from);
            t.sent += n;
            if (t.sent == bytes.length) {
                if (bytes.length % packet != 0 || n < r.length) toPhone.poll();
                else { t.bytes = new byte[0]; t.sent = 0; } // the empty packet is still to come
            }
            bytesRead += n;
            reply(r.number, 0, bytes, from, n);
        }
    }

    private void answerEventReads() throws IOException {
        while (!eventReads.isEmpty() && !events.isEmpty()) {
            byte[] e = events.poll();
            reply(eventReads.poll().number, 0, e, 0, e.length);
        }
    }

    private synchronized void send(byte[] container) {
        toPhone.add(new Transfer(container));
        try { answerReads(); } catch (IOException e) { close(); }
    }

    /** Puts the pieces of what the phone sends together to whole containers. */
    private void receive(byte[] data) {
        byte[] all = join(unfinished, data);
        int at = 0;
        while (all.length - at >= 12) {
            int n = ByteBuffer.wrap(all, at, 4).order(ByteOrder.LITTLE_ENDIAN).getInt();
            if (n < 12 || all.length - at < n) break;
            fromPhone.add(Arrays.copyOfRange(all, at, at + n));
            at += n;
        }
        unfinished = Arrays.copyOfRange(all, at, all.length);
    }

    private void control(int number, byte[] setup, int length) throws IOException {
        int type = setup[0] & 0xFF, request = setup[1] & 0xFF, kind = setup[3] & 0xFF, index = setup[2] & 0xFF;
        byte[] answer = null;
        boolean known = true;
        if (type == 0x80 && request == 6) { answer = descriptor(kind, index); known = answer != null; }
        else if ((type & 0x9F) == 0x80 && request == 0) answer = new byte[]{1, 0};      // status: self-powered
        else if (type == 0x80 && request == 8) answer = new byte[]{1};                  // configuration
        else if (type == 0x81 && request == 10) answer = new byte[]{0};                 // alternate setting
        else if (type == 0xA1 && request == 0x67) answer = new byte[]{4, 0, 1, 0x20};   // PTP: Get Device Status → OK
        else if (type == 0x21 && request == 0x64) { cancelRequests++; dropAnswers(); say("cancel request"); }
        else if (type == 0x21 && request == 0x66) { resets++; dropAnswers(); }
        else if ((type & 0x60) != 0) known = false;
        if (!known) reply(number, EPIPE, null, 0, 0);
        else if ((type & 0x80) == 0) reply(number, 0, null, 0, length);
        else reply(number, 0, answer, 0, answer == null ? 0 : Math.min(length, answer.length));
    }

    private synchronized void dropAnswers() { toPhone.clear(); }

    /** Sony's vendor number, and a product number of nobody: SCAI does not look at it, and the FX30's own is not known here. */
    private byte[] descriptor(int kind, int index) {
        ByteBuffer b = little(256);
        switch (kind) {
            case 1 -> { // device
                b.put(new byte[]{18, 1}).putShort((short) (superSpeed ? 0x0300 : 0x0200)).put(new byte[]{0, 0, 0, (byte) (superSpeed ? 9 : 64)});
                b.putShort((short) 0x054C).putShort((short) 0x0FFF).putShort((short) 0x0300).put(new byte[]{1, 2, 3, 1});
            }
            case 2 -> { // configuration, one Still Image interface, three endpoints
                b.put(new byte[]{9, 2, 0, 0, 1, 1, 0, (byte) 0xC0, 1});
                b.put(new byte[]{9, 4, 0, 0, 3, 6, 1, 1, 0});
                for (int endpoint : new int[]{0x81, 0x02, 0x83}) {
                    boolean interrupt = endpoint == 0x83;
                    b.put(new byte[]{7, 5, (byte) endpoint, (byte) (interrupt ? 3 : 2)}).putShort((short) (interrupt ? 64 : packet)).put((byte) (interrupt ? 4 : 0));
                    if (superSpeed) b.put(new byte[]{6, 0x30, (byte) (interrupt ? 0 : 4), 0}).putShort((short) (interrupt ? 64 : 0));
                }
                b.putShort(2, (short) b.position());
            }
            case 3 -> { // texts
                if (index == 0) { b.put(new byte[]{4, 3, 9, 4}); break; }
                String text = switch (index) { case 1 -> "Sony"; case 2 -> model; case 3 -> "SIM00000000001"; default -> null; };
                if (text == null) return null;
                byte[] t = text.getBytes(StandardCharsets.UTF_16LE);
                b.put((byte) (2 + t.length)).put((byte) 3).put(t);
            }
            case 15 -> { // what SuperSpeed adds
                if (!superSpeed) return null;
                b.put(new byte[]{5, 15, 22, 0, 2, 7, 16, 2, 2, 0, 0, 0, 10, 16, 3, 0, 14, 0, 1, 10, (byte) 0xFF, 1});
            }
            default -> { return null; }
        }
        return Arrays.copyOf(b.array(), b.position());
    }

    // ------------------------------------------------------------------------------------------------ the simulated camera (PTP/IP)

    private static ByteBuffer little(int size) { return ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN); }
    private static ByteBuffer little(byte[] bytes) { return ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN); }
    private static int number(DataInputStream i) throws IOException { return Integer.reverseBytes(i.readInt()); }
    private static byte[] join(byte[] a, byte[] b) { byte[] all = Arrays.copyOf(a, a.length + b.length); System.arraycopy(b, 0, all, a.length, b.length); return all; }

    private void connectCamera() throws IOException {
        command = new Socket("127.0.0.1", cameraPort);
        command.setTcpNoDelay(true);
        answers = new DataInputStream(new BufferedInputStream(command.getInputStream(), 1 << 20));
        orders = new DataOutputStream(new BufferedOutputStream(command.getOutputStream()));
        byte[] name = "USB\0".getBytes(StandardCharsets.UTF_16LE);
        ByteBuffer hello = little(8 + 16 + name.length + 4);
        hello.putInt(hello.capacity()).putInt(1).put(new byte[16]).put(name).putInt(0x10000);
        orders.write(hello.array());
        orders.flush();
        int length = number(answers), kind = number(answers);
        answers.readFully(new byte[length - 8]);
        if (kind != 2) throw new IOException("the simulated camera refused");

        event = new Socket("127.0.0.1", cameraPort);
        event.setTcpNoDelay(true);
        event.getOutputStream().write(little(12).putInt(12).putInt(3).putInt(1).array());
        DataInputStream messages = new DataInputStream(event.getInputStream());
        length = number(messages);
        messages.readFully(new byte[length - 4]);
        inBackground(() -> {
            try {
                while (true) {
                    int n = number(messages), k = number(messages);
                    byte[] rest = new byte[n - 8];
                    messages.readFully(rest);
                    if (k != 8) continue;
                    ByteBuffer e = little(rest);
                    short code = e.getShort();
                    int transaction = e.getInt();
                    byte[] container = container(4, code, transaction, Arrays.copyOfRange(rest, 6, rest.length));
                    synchronized (this) { events.add(container); answerEventReads(); }
                }
            } catch (IOException e) { if (open) say("the event channel closed"); }
        });
    }

    /** A USB container: 1 = command, 2 = data, 3 = answer, 4 = event. */
    private static byte[] container(int kind, short code, int transaction, byte[] content) {
        ByteBuffer b = little(12 + content.length);
        return b.putInt(b.capacity()).putShort((short) kind).putShort(code).putInt(transaction).put(content).array();
    }

    private void talkToCamera() {
        try {
            while (open) {
                byte[] order = fromPhone.take();
                if (order.length < 12) return;
                ByteBuffer b = little(order);
                b.getInt();
                int kind = b.getShort() & 0xFFFF, operation = b.getShort() & 0xFFFF, transaction = b.getInt();
                if (kind != 1) { say("data without a command"); continue; }
                byte[] data = null;
                if (SENDS_DATA.contains(operation)) {
                    byte[] d = fromPhone.take();
                    if (d.length < 12) return;
                    data = Arrays.copyOfRange(d, 12, d.length);
                }
                if (command == null) connectCamera();
                ByteBuffer p = little(18 + order.length - 12);
                p.putInt(p.capacity()).putInt(6).putInt(data == null ? 1 : 2).putShort((short) operation).putInt(transaction).put(order, 12, order.length - 12);
                orders.write(p.array());
                if (data != null) {
                    orders.write(little(20).putInt(20).putInt(9).putInt(transaction).putLong(data.length).array());
                    ByteBuffer end = little(12 + data.length);
                    orders.write(end.putInt(end.capacity()).putInt(12).putInt(transaction).put(data).array());
                }
                orders.flush();

                ByteArrayOutputStream body = null;
                byte[] answer = null;
                while (answer == null) {
                    int length = number(answers), type = number(answers);
                    byte[] rest = new byte[length - 8];
                    answers.readFully(rest);
                    if (type == 9) body = new ByteArrayOutputStream(1 << 17);
                    else if ((type == 10 || type == 12) && body != null) body.write(rest, 4, rest.length - 4);
                    else if (type == 7) answer = container(3, little(rest).getShort(), transaction, Arrays.copyOfRange(rest, 6, rest.length));
                }
                if (hang) { hang = false; say("the answer to 0x" + Integer.toHexString(operation) + " is held back for 12 s"); Thread.sleep(12_000); }
                if (body != null) {
                    byte[] content = operation == 0x1001 && System.getProperty("mtp") != null ? withoutSony(body.toByteArray()) : body.toByteArray();
                    byte[] container = container(2, (short) operation, transaction, content);
                    if (!emptyPackets && container.length % packet == 0) { send(join(container, answer)); continue; }
                    send(container);
                }
                send(answer);
            }
        } catch (Exception e) {
            if (open) { say("the camera's side ended: " + e); close(); }
        }
    }

    /** The camera's description without the operations from 0x9000 on. */
    private static byte[] withoutSony(byte[] info) {
        ByteBuffer b = little(info);
        int list = 8 + 1 + 2 * (info[8] & 0xFF) + 2, count = b.getInt(list), from = list + 4, kept = 0; // versions, a text, the functional mode
        ByteArrayOutputStream operations = new ByteArrayOutputStream();
        for (int i = 0; i < count; i++) {
            if ((b.getShort(from + 2 * i) & 0xF000) == 0x9000) continue;
            operations.write(info, from + 2 * i, 2);
            kept++;
        }
        int rest = from + 2 * count;
        ByteBuffer r = little(from + operations.size() + info.length - rest);
        return r.put(info, 0, list).putInt(kept).put(operations.toByteArray()).put(info, rest, info.length - rest).array();
    }

    /** Looks for switches once a second, and says every five seconds what goes over the cable. */
    private void watch() {
        long bytesBefore = 0, transfersBefore = 0;
        String last = "";
        for (int second = 1; open; second++) {
            try {
                Thread.sleep(1000);
                for (String name : new String[]{"hang", "stall", "nozlp", "zlp"}) {
                    if (!Files.deleteIfExists(switches.resolve(name))) continue;
                    say("switch: " + name);
                    switch (name) {
                        case "hang" -> hang = true;
                        case "stall" -> stall = true;
                        default -> emptyPackets = name.equals("zlp");
                    }
                }
            } catch (Exception e) { return; }
            if (second % 5 != 0) continue;
            String now = String.format(Locale.ROOT, "read %.1f MB/s, %d transfers/s, largest read %d bytes, cancelled %d, cancel requests %d, resets %d",
                (bytesRead - bytesBefore) / 5e6, (transfers - transfersBefore) / 5, largestRead, cancelled, cancelRequests, resets);
            bytesBefore = bytesRead;
            transfersBefore = transfers;
            if (!now.equals(last)) { last = now; say(now); }
        }
    }
}
