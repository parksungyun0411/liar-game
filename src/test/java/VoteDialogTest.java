import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Vector;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.*;

// 창을 실제로 띄우는 부분만 가짜로 두고, 창이 떠 있는 동안 사용자가 한 일을 대신한다.
class VoteDialogTest {

    @Test
    void choosingANameAndClosingTheWindowIsNotAVote() {
        assertNull(resultAfter(dialog -> dialog.voteList.setSelectedIndex(1)));
    }

    @Test
    void theButtonVotesForTheChosenNameAndNeedsAChoice() {
        assertEquals("나", resultAfter(dialog -> {
            dialog.voteList.clearSelection();
            dialog.vButton.doClick();
            verify(dialog, never()).dispose(); // 고르지 않았으면 창을 그대로 둔다
            dialog.voteList.setSelectedIndex(1);
            dialog.vButton.doClick();
            verify(dialog).dispose();
        }));
    }

    private interface User {
        void act(VoteDialog dialog);
    }

    private static String resultAfter(User user) {
        VoteDialog dialog = mock(VoteDialog.class, CALLS_REAL_METHODS);
        dialog.candidates = new Vector<>(List.of("가", "나"));
        dialog.vButton = new RoundedButton("투표하기");
        doNothing().when(dialog).setContentPane(any());
        doNothing().when(dialog).dispose();
        doAnswer(call -> {
            user.act(dialog);
            return null;
        }).when(dialog).setUi();
        return dialog.getResult();
    }
}
