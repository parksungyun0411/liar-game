import java.util.*;

// 한 판의 투표함. 소켓·화면과 떼어 두어 단위 테스트로 확인한다.
// 여러 수신 스레드가 쓰므로 LiarServer 를 잠근 상태에서 부른다.
class VoteBox {
    private final List<String> candidates; // 투표를 시작할 때 남아 있던 참가자, 입장한 순서
    private final Map<String, String> votes = new HashMap<>(); // 투표한 사람 -> 지목한 사람

    VoteBox(List<String> candidates) {
        this.candidates = candidates;
    }

    // 참가자의 첫 표만 받는다. 후보가 아닌 이름(투표 창을 그냥 닫으면 "null"이 온다)은 기권으로 남는다.
    boolean add(String voter, String target) {
        if (!candidates.contains(voter) || votes.containsKey(voter)) return false;
        votes.put(voter, target);
        return true;
    }

    // 아직 접속해 있는 참가자가 모두 투표했는지
    boolean isComplete(List<String> connected) {
        for (String id : candidates) {
            if (connected.contains(id) && !votes.containsKey(id)) return false;
        }
        return true;
    }

    // 최다 득표자. 동점이면 먼저 입장한 사람, 유효한 표가 없으면 빈 문자열이다.
    String mostVoted() {
        int max = 0;
        String voteId = "";
        for (String id : candidates) {
            int count = Collections.frequency(votes.values(), id);
            if (count > max) {
                max = count;
                voteId = id;
            }
        }
        return voteId;
    }
}
