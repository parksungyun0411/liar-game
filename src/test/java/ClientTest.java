import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;

import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.io.*;
import java.net.Socket;
import java.util.List;
import java.util.Vector;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.*;

class ClientTest {

    @Test
    void timerCountsEverySecondAndEndsEmpty() {
        JTextField tf = mock(JTextField.class);
        mock(Client.class, CALLS_REAL_METHODS).printTimer(tf, 3);
        verify(tf, timeout(4000)).setText("");
        InOrder order = inOrder(tf);
        order.verify(tf).setText("3초");
        order.verify(tf).setText("2초");
        order.verify(tf).setText("1초");
        order.verify(tf).setText("");
        verifyNoMoreInteractions(tf);
    }

    // 투표하지 않고 창을 그대로 둔 라이어가 지목된 상황이다.
    @Test
    void openVoteWindowDoesNotStopTheClientAndClosesWhenTheVoteEnds() throws Exception {
        LiarServer server = LiarServerTest.startServer();
        // 모달 창처럼 닫힐 때까지 이벤트를 처리하며 기다린다. mockConstruction 은 부른 스레드에서만 듣는다.
        MockedConstruction<?>[] dialogs = new MockedConstruction<?>[1];
        SwingUtilities.invokeAndWait(() -> dialogs[0] = mockConstruction(VoteDialog.class, (dialog, context) -> {
            SecondaryLoop open = Toolkit.getDefaultToolkit().getSystemEventQueue().createSecondaryLoop();
            when(dialog.getResult()).thenAnswer(call -> {
                open.enter();
                return null;
            });
            doAnswer(call -> open.exit()).when(dialog).dispose();
        }));
        try {
            ClientUi cui = mockUi(server);
            Client client = new Client(cui);
            OneClientModul toClient = server.v.get(0);
            toClient.send("gmlist가");
            toClient.send("gmvote");
            toClient.send("투표 중에 온 안내");
            verify(cui.ta, timeout(3000)).append("투표 중에 온 안내\n");
            SwingUtilities.invokeAndWait(() -> assertEquals(1, dialogs[0].constructed().size()));
            VoteDialog dialog = (VoteDialog) dialogs[0].constructed().get(0);
            verify(dialog, never()).dispose();

            toClient.send("gmvoteend");
            verify(dialog, timeout(3000)).dispose();

            toClient.send("gmvotecom가");
            verify(cui.chatTf, timeout(3000)).setEnabled(true);
            verify(cui.chatTf, timeout(3000)).addActionListener(client.enter3);
            Thread lockTimer = client.chatTimeTh;
            toClient.send("gm올언락");
            verify(cui.chatTf, timeout(3000).times(2)).setEnabled(true);
            lockTimer.join(3000);
            assertFalse(lockTimer.isAlive()); // 게임이 끝난 뒤 채팅을 다시 잠그지 않는다
            verify(cui.chatTf, never()).setEnabled(false);
        } finally {
            server.ss.close();
            for (OneClientModul ocm : server.v) ocm.closeAll();
            SwingUtilities.invokeAndWait(() -> dialogs[0].close());
        }
    }

    @Test
    void leavingOnPurposeReturnsToLoginOnceWithoutANotice() throws IOException {
        Client client = connectedClient();
        try (MockedStatic<JOptionPane> dialogs = mockStatic(JOptionPane.class)) {
            client.actionPerformed(new ActionEvent(client.cui.endBtn, 0, ""));
            client.run(); // 소켓이 닫혀 읽기가 실패한다
            dialogs.verifyNoInteractions();
        }
        verify(client.s, atLeastOnce()).close();
        verify(client.ui).reopen();
    }

    @Test
    void lostConnectionIsAnnouncedAndReturnsToLoginOnce() throws IOException {
        Client client = connectedClient();
        try (MockedStatic<JOptionPane> dialogs = mockStatic(JOptionPane.class)) {
            client.run();
            dialogs.verify(() -> JOptionPane.showMessageDialog(null, "서버와 연결이 끊겼습니다."));
            dialogs.verifyNoMoreInteractions();
        }
        verify(client.cui).dispose();
        verify(client.ui).reopen();
    }

    @Test
    void kickedPlayerSeesTheReasonAndReturnsToLoginOnce() throws IOException {
        Client client = connectedClient("gmkicked");
        try (MockedStatic<JOptionPane> dialogs = mockStatic(JOptionPane.class)) {
            client.run();
            dialogs.verify(() -> JOptionPane.showMessageDialog(null, "관리자에 의해 강퇴당하셨습니다.", "강퇴", 0));
            dialogs.verifyNoMoreInteractions();
        }
        verify(client.cui).dispose();
        verify(client.ui).reopen();
    }

    // "null"은 쓸 수 있는 닉네임이라 기권 표시로 보내면 그 사람의 표가 된다.
    @Test
    void closingTheVoteWindowSendsNoName() throws IOException {
        Client client = connectedClient();
        ByteArrayOutputStream sent = new ByteArrayOutputStream();
        client.dos = new DataOutputStream(sent);
        try (MockedConstruction<VoteDialog> dialogs = mockConstruction(VoteDialog.class)) {
            client.openVote(new Vector<>(List.of("가", "null")));
        }
        assertEquals("cVote", new DataInputStream(new ByteArrayInputStream(sent.toByteArray())).readUTF());
    }

    // 서버가 received 를 보낸 뒤 연결이 끊긴 클라이언트. mockStatic 은 부른 스레드에서만 듣기 때문에
    // 수신 스레드가 하는 일(run)을 테스트 스레드에서 돌린다.
    private Client connectedClient(String... received) throws IOException {
        ByteArrayOutputStream fromServer = new ByteArrayOutputStream();
        for (String msg : received) new DataOutputStream(fromServer).writeUTF(msg);
        Client client = mock(Client.class, CALLS_REAL_METHODS);
        client.id = "가";
        client.s = mock(Socket.class);
        client.dis = new DataInputStream(new ByteArrayInputStream(fromServer.toByteArray()));
        client.cui = mock(ClientUi.class);
        client.cui.endBtn = mock(RoundedButton.class);
        client.ui = client.cui.ui = mock(LoginUi.class);
        client.listenTh = Thread.currentThread();
        return client;
    }

    // 창과 안내 대화상자만 가짜로 두고 실제 서버에 접속한다.
    @Test
    void refusedClientSeesTheReasonAndReturnsToLogin() throws IOException {
        LiarServer server = LiarServerTest.startServer();
        try {
            for (int i = 0; i < 8; i++) server.v.add(mock(OneClientModul.class));
            assertRefused(server, "해당 서버의 인원이 가득 찼습니다", "인원 초과");
            server.v.clear();

            server.gameThread = new Thread(() -> server.sleepTh(60));
            server.gameThread.start();
            assertRefused(server, "해당 서버의 게임이 시작되었습니다.", "게임 시작");
            server.gameThread.interrupt();
        } finally {
            server.ss.close();
        }
    }

    private void assertRefused(LiarServer server, String message, String title) {
        ClientUi cui = mockUi(server);
        try (MockedStatic<JOptionPane> dialogs = mockStatic(JOptionPane.class)) {
            Client client = new Client(cui);
            assertEquals(null, client.listenTh);
            dialogs.verify(() -> JOptionPane.showMessageDialog(null, message, title, 0));
            dialogs.verifyNoMoreInteractions();
        }
        verify(cui.ui).reopen();
    }

    private ClientUi mockUi(LiarServer server) {
        ClientUi cui = mock(ClientUi.class);
        cui.ui = mock(LoginUi.class);
        cui.ui.clientBTn = mock(RoundedButton.class);
        cui.ip = "localhost";
        cui.port = String.valueOf(server.ss.getLocalPort());
        cui.id = "가";
        cui.ta = mock(JTextArea.class);
        cui.sp = mock(JScrollPane.class, RETURNS_DEEP_STUBS);
        cui.topicTf = mock(JTextField.class);
        cui.timeTf = mock(JTextField.class);
        cui.chatTf = mock(JTextField.class);
        cui.endBtn = mock(RoundedButton.class);
        return cui;
    }
}
