import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;

import javax.swing.*;
import java.awt.*;
import java.io.IOException;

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
