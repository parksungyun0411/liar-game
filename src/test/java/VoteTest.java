import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VoteTest {

    private static final List<String> PLAYERS = List.of("가", "나", "다", "라");

    @Test
    void mostVotedPlayerIsAccused() {
        VoteBox box = new VoteBox(PLAYERS);
        box.add("가", "다");
        box.add("나", "다");
        box.add("다", "가");
        assertEquals("다", box.mostVoted());
    }

    @Test
    void tieGoesToThePlayerWhoJoinedFirst() {
        VoteBox box = new VoteBox(PLAYERS);
        box.add("가", "라");
        box.add("나", "라");
        box.add("다", "나");
        box.add("라", "나");
        assertEquals("나", box.mostVoted());
    }

    @Test
    void nobodyIsAccusedWithoutValidVotes() {
        VoteBox box = new VoteBox(PLAYERS);
        assertEquals("", box.mostVoted());
        assertTrue(box.add("가", "null")); // 투표 창을 닫은 기권
        assertEquals("", box.mostVoted());
    }

    @Test
    void secondVoteFromTheSamePlayerIsIgnored() {
        VoteBox box = new VoteBox(PLAYERS);
        assertTrue(box.add("가", "나"));
        assertFalse(box.add("가", "다"));
        assertFalse(box.add("가", "다"));
        box.add("다", "나");
        assertEquals("나", box.mostVoted());
        assertFalse(box.isComplete(PLAYERS));
    }

    @Test
    void voteFromSomeoneOutsideTheGameIsIgnored() {
        VoteBox box = new VoteBox(PLAYERS);
        assertFalse(box.add("마", "가"));
        assertEquals("", box.mostVoted());
    }

    @Test
    void voteEndsWhenEveryConnectedPlayerHasVoted() {
        VoteBox box = new VoteBox(PLAYERS);
        box.add("가", "나");
        box.add("나", "가");
        assertFalse(box.isComplete(PLAYERS));
        // "가"가 투표하고 나갔다. 표는 2개, 접속자는 3명이고 "다"와 "라"가 아직 투표하지 않았다.
        assertFalse(box.isComplete(List.of("나", "다", "라")));
        box.add("다", "가");
        assertFalse(box.isComplete(List.of("나", "다", "라")));
        // "라"도 투표하지 않고 나가면 남은 사람은 모두 투표한 것이다.
        assertTrue(box.isComplete(List.of("나", "다")));
    }

    @Test
    void liarWinsWhenSomeoneElseIsAccused() {
        assertTrue(GameManager.liarWins("가", "나", "사과", "10초초과"));
        assertTrue(GameManager.liarWins("가", "", "사과", "10초초과"));
    }

    @Test
    void accusedLiarWinsOnlyByGuessingTheTopic() {
        assertTrue(GameManager.liarWins("가", "가", "사과", "사과"));
        assertFalse(GameManager.liarWins("가", "가", "사과", "배"));
        assertFalse(GameManager.liarWins("가", "가", "사과", "10초초과"));
    }
}
