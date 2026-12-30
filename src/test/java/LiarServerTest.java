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

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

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

        // prefix 로 시작하는 메시지가 올 때까지 읽고, 읽은 것을 모두 돌려준다. 찾는 메시지가 마지막이다.
        List<String> readUntil(String prefix) throws IOException {
            List<String> read = new ArrayList<>();
            do read.add(in.readUTF()); while (!read.get(read.size() - 1).startsWith(prefix));
            return read;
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
        return new LiarServer(sui) {
            // 10초짜리 차례는 0.5초로 줄이고, 투표 시간 20초는 그대로 둔다
            @Override
            void sleepTh(int seconds) {
                try {
                    sleep(seconds * (seconds > 10 ? 1000L : 50L));
                } catch (InterruptedException e) {
                }
            }
        };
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
    void nicknameSentByteByByteIsCutOffAfterFiveSeconds() throws IOException {
        Player slow = new Player();
        pool.submit(() -> {
            slow.out.writeShort(9);
            for (byte b : "가나다".getBytes("UTF-8")) {
                Thread.sleep(2000);
                slow.out.write(b);
            }
            return null;
        });
        assertEquals(-1, slow.in.read());
        assertEquals(0, server.v.size());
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

    // 한 판을 처음부터 끝까지 진행하면서, 채팅 잠금을 무시하고 계속 말하는 클라이언트를 흉내 낸다.
    @Test
    void onlyThePlayerWhoseTurnItIsCanChatDuringTheGame() throws IOException {
        Map<String, Player> game = startGame("가", "나", "다");
        String liar = "";
        for (String id : game.keySet()) {
            if (last(game.get(id).readUntil("gm")).startsWith("gmliar:")) liar = id;
        }
        Player observer = game.get("가");
        List<String> expected = new ArrayList<>();
        List<String> seen = observer.readUntil("gm채팅락");
        everyoneSays(game, "잠금 중");
        for (int turn = 0; turn < 3; turn++) {
            seen.addAll(observer.readUntil("gm채팅언락"));
            expected.add(last(seen).substring("gm채팅언락".length()) + ">> 설명");
            everyoneSays(game, "설명");
            everyoneSays(game, "설명"); // 자기 차례에도 한마디만 전달한다
        }
        seen.addAll(observer.readUntil("gmvote"));
        everyoneSays(game, "투표 중");
        for (Player p : game.values()) p.out.writeUTF("cVote" + liar);
        seen.addAll(observer.readUntil("gmvotecom" + liar));
        assertTrue(seen.contains("gmvoteend"));
        everyoneSays(game, "추리");
        expected.add(liar + ">> 추리");
        seen.addAll(observer.readUntil("gm올언락"));
        assertTrue(seen.contains("gmresultliarLose"));
        seen.removeIf(msg -> !msg.contains(">> "));
        assertEquals(expected, seen);

        game.get("나").out.writeUTF("chat끝"); // 게임이 끝나면 누구나 말할 수 있다
        observer.readUntil("나>> 끝");
    }

    @Test
    void voteEndsWhenTheOnlyPlayerWhoHasNotVotedLeaves() throws Exception {
        Map<String, Player> game = startGame("가", "나", "다");
        for (Player p : game.values()) p.readUntil("gmvote");
        game.get("가").out.writeUTF("cVote다");
        game.get("나").out.writeUTF("cVote다");
        while (true) { // 두 표가 먼저 들어간 다음에 나가야 한다
            synchronized (server) {
                if (server.voteBox.isComplete(List.of("가", "나"))) break;
            }
            Thread.sleep(10);
        }
        game.get("다").s.close();
        game.get("가").readUntil("gmresult"); // 투표 시간 20초를 다 기다리면 읽기 제한 10초에 걸린다
    }

    @Test
    void kickIsAnnouncedOnlyOnce() throws IOException {
        Player stays = new Player(), kicked = new Player();
        assertEquals("true", stays.enter("가"));
        assertEquals("true", kicked.enter("나"));
        stays.readUntil("나 님이 입장");
        when(server.sui.idBox.getSelectedItem()).thenReturn("나");
        server.kick();
        verify(server.sui.idBox, timeout(3000)).removeItem("나"); // 수신 스레드의 퇴장 처리가 끝났다
        stays.out.writeUTF("chat확인");
        assertEquals(List.of("나님이 강퇴당했습니다..", "가>> 확인"), stays.readUntil("가>> 확인"));
        kicked.readUntil("gmkicked");
    }

    private Map<String, Player> startGame(String... ids) throws IOException {
        Map<String, Player> game = new LinkedHashMap<>();
        for (String id : ids) {
            game.put(id, new Player());
            assertEquals("true", game.get(id).enter(id));
        }
        server.gameThread = new Thread(server);
        server.gameThread.start();
        return game;
    }

    private static void everyoneSays(Map<String, Player> game, String msg) throws IOException {
        for (Player p : game.values()) p.out.writeUTF("chat" + msg);
    }

    private static String last(List<String> list) {
        return list.get(list.size() - 1);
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
