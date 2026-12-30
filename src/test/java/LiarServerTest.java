import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.*;
import java.io.*;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.*;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;

// 창만 가짜로 두고 LiarServer 를 실제 소켓으로 띄워 확인한다.
class LiarServerTest {

    private LiarServer server;
    private final List<Player> players = new CopyOnWriteArrayList<>();
    private final ExecutorService pool = Executors.newCachedThreadPool();

    class Player {
        final Socket s = new Socket("localhost", server.ss.getLocalPort());
        final DataInputStream in = new DataInputStream(s.getInputStream());
        final DataOutputStream out = new DataOutputStream(s.getOutputStream());

        Player() throws IOException {
            players.add(this);
            s.setSoTimeout(10000);
        }

        String enter(String id) throws IOException {
            out.writeUTF(id);
            return in.readUTF();
        }
    }

    static LiarServer startServer() throws IOException {
        ServerUi sui = mock(ServerUi.class);
        sui.ui = mock(LoginUi.class);
        sui.ui.port = String.valueOf(freePort());
        sui.ta = mock(JTextArea.class);
        sui.sp = mock(JScrollPane.class, RETURNS_DEEP_STUBS);
        sui.idBox = mock(JComboBox.class);
        sui.chatTf = mock(JTextField.class);
        sui.startBtn = mock(JButton.class);
        sui.banBtn = mock(JButton.class);
        sui.endBtn = mock(JButton.class);
        return new LiarServer(sui);
    }

    // 서버에 0번 포트를 넘기면 macOS 에서는 다른 프로그램이 127.0.0.1 에 열어 둔 포트가 나올 수 있고,
    // 그러면 테스트가 그 프로그램에 접속한다. 127.0.0.1 에서 비어 있는 포트를 먼저 골라 넘긴다.
    private static int freePort() throws IOException {
        try (ServerSocket probe = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            return probe.getLocalPort();
        }
    }

    @BeforeEach
    void setUp() throws IOException {
        server = startServer();
    }

    @AfterEach
    void tearDown() throws IOException {
        for (Player p : players) p.s.close();
        server.ss.close();
        pool.shutdownNow();
    }

    // 여러 수신 스레드가 같은 사람에게 채팅을 전달하는 상황이다.
    @Test
    void messagesSentFromManyThreadsArriveIntact() throws Exception {
        Player p = new Player();
        assertEquals("true", p.enter("가"));
        p.in.readUTF(); // 입장 안내
        OneClientModul ocm = server.v.get(0);

        int threads = 8, perThread = 2000;
        List<String> sent = new ArrayList<>();
        for (int t = 0; t < threads; t++) {
            List<String> mine = new ArrayList<>();
            for (int i = 0; i < perThread; i++) mine.add(t + "번 스레드 " + i + "번째 " + "말".repeat(i % 50));
            sent.addAll(mine);
            pool.submit(() -> mine.forEach(ocm::send));
        }

        List<String> received = new ArrayList<>();
        while (received.size() < sent.size()) received.add(p.in.readUTF());
        Collections.sort(sent);
        Collections.sort(received);
        assertEquals(sent, received);
    }

    @Test
    void connectionWithoutNicknameDoesNotBlockOthersAndIsClosed() throws IOException {
        Player silent = new Player();
        assertEquals("true", new Player().enter("나"));
        silent.s.setSoTimeout(1);
        assertThrows(SocketTimeoutException.class, silent.in::read); // 닉네임을 기다리는 중에 "나"가 들어왔다
        silent.s.setSoTimeout(10000);
        assertEquals(-1, silent.in.read());
    }

    @Test
    void onlyEightOfTheSimultaneousConnectionsEnter() throws Exception {
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < 12; i++) ids.add("사람" + i);
        List<String> answers = enterTogether(ids);
        assertEquals(8, Collections.frequency(answers, "true"));
        assertEquals(4, Collections.frequency(answers, "falsefull"));
        assertEquals(8, server.v.size());
    }

    @Test
    void onlyOneOfTheSimultaneousSameNicknamesEnters() throws Exception {
        List<String> answers = enterTogether(Collections.nCopies(6, "가"));
        assertEquals(1, Collections.frequency(answers, "true"));
        assertEquals(5, Collections.frequency(answers, "falseid"));
    }

    @Test
    void invalidNicknameAndRunningGameAreRefused() throws IOException {
        assertEquals("falsename", new Player().enter("gm가"));
        assertEquals("falsename", new Player().enter("가(나"));
        server.gameThread = new Thread(() -> server.sleepTh(60));
        server.gameThread.start();
        assertEquals("3초후", new Player().enter("가"));
        server.gameThread.interrupt();
        assertEquals(0, server.v.size());
    }

    // 접속을 모두 맺은 다음 닉네임을 한꺼번에 보낸다.
    private List<String> enterTogether(List<String> ids) throws Exception {
        CyclicBarrier ready = new CyclicBarrier(ids.size());
        List<Future<String>> results = new ArrayList<>();
        for (String id : ids) {
            Player p = new Player();
            results.add(pool.submit(() -> {
                ready.await();
                return p.enter(id);
            }));
        }
        List<String> answers = new ArrayList<>();
        for (Future<String> r : results) answers.add(r.get());
        return answers;
    }
}
