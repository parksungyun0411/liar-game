import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import javax.swing.*;
import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class ClientTest {

    @Test
    void timerFieldIsEmptyWhenTimeIsUp() {
        JTextField tf = mock(JTextField.class);
        mock(Client.class, CALLS_REAL_METHODS).printTimer(tf, 1);
        verify(tf, after(1500).never()).setText("0초");
        verify(tf).setText("");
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
        ClientUi cui = mock(ClientUi.class);
        cui.ui = mock(LoginUi.class);
        cui.ui.clientBTn = mock(RoundedButton.class);
        cui.ip = "localhost";
        cui.port = String.valueOf(server.ss.getLocalPort());
        cui.id = "가";
        cui.chatTf = mock(JTextField.class);
        cui.endBtn = mock(RoundedButton.class);
        try (MockedStatic<JOptionPane> dialogs = mockStatic(JOptionPane.class)) {
            Client client = new Client(cui);
            assertEquals(null, client.listenTh);
            dialogs.verify(() -> JOptionPane.showMessageDialog(null, message, title, 0));
            dialogs.verifyNoMoreInteractions();
        }
        verify(cui.ui).reopen();
    }
}
