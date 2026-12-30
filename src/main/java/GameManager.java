

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;

public class GameManager {

    String topic;
    String liar;
    Scanner sc;
    ArrayList<String> topicList;
    List<String> playerList; // 시작할 때의 참가자. 도중에 나간 사람도 남아 있다.
    LiarServer ls;

    GameManager(LiarServer ls) {
        this.ls = ls;
        playerList = ls.connectedIds();
        if (playerList.isEmpty()) return;
        setTopic();
        setLair();
        for (OneClientModul ocm : new ArrayList<>(ls.v)) {
            if (ocm.chatId.equals(liar)) {
                ocm.send("gmliar:" + liar);
            } else {
                ocm.send("gmtopic:" + topic);
            }
        }
        try {
            oneChat();
            vote();
            liarSelect();
        } finally {
            unlockAll();
        }
    }

    void lockChat() {
        synchronized (ls) {
            ls.chatLocked = true;
        }
        gm("채팅락");
    }

    void unlockAll() {
        synchronized (ls) {
            ls.chatLocked = false;
        }
        gm("올언락");
    }

    void oneChat() {
        ls.ocm.broadcast("채팅이 잠깁니다.");
        ls.ocm.broadcast("10초 후 순서대로 주제를 한마디로 설명하세요.");
        lockChat();
        ls.sleepTh(10);
        List<String> order = new ArrayList<>(playerList);
        Collections.shuffle(order);
        for (String id : order) {
            if (!ls.connectedIds().contains(id)) continue; // 도중에 나간 사람은 건너뛴다
            ls.ocm.broadcast(id + "님이 입력중입니다.");
            letSpeak(id);
            gm("채팅언락" + id);
            ls.sleepTh(10);
        }
        letSpeak(null);
    }

    void letSpeak(String id) {
        synchronized (ls) {
            ls.speaker = id;
        }
    }

    public void setTopic() {

        File topicListFile = new File("주제.txt");
        try {
            sc = new Scanner(topicListFile, StandardCharsets.UTF_8);
        } catch (IOException e) {
            System.out.println("파일을 찾을 수 없습니다.");
        }

        topicList = new ArrayList<>();
        while (sc.hasNextLine()) {
            topicList.add(sc.nextLine());
        }

        Random topicGenerator = new Random();
        int topicListIndex = topicGenerator.nextInt(topicList.size());
        topic = topicList.get(topicListIndex);

    }

    public void setLair() {

        Random lairSelector = new Random();
        int listIndex = lairSelector.nextInt(playerList.size());
        liar = playerList.get(listIndex);

    }

    public void vote() {
        List<String> candidates = new ArrayList<>(playerList);
        candidates.retainAll(ls.connectedIds());
        for (String id : candidates) {
            gm("list" + id);
        }
        synchronized (ls) {
            ls.voteBox = new VoteBox(candidates);
            ls.voting = true;
        }
        gm("vote");
        ls.sleepTh(20);
        synchronized (ls) {
            ls.voting = false;
            Thread.interrupted(); // 마감 직전에 들어온 표의 interrupt 가 라이어 추리 대기를 끊지 않게 지운다
        }
        gm("voteend");
    }

    void liarSelect() {
        String voteId = ls.voteBox.mostVoted();
        String liarTopic = "10초초과";
        if (liar.equals(voteId)) {
            synchronized (ls) {
                ls.guesser = liar;
                ls.speaker = liar;
            }
            gm("votecom" + voteId);
            ls.ocm.broadcast("라이어를 찾았습니다.");
            ls.ocm.broadcast("Liar: " + liar);
            ls.ocm.broadcast("라이어가 제시어를 추리중입니다.");
            ls.sleepTh(10);
            synchronized (ls) {
                ls.guesser = null;
                ls.speaker = null;
                liarTopic = ls.liarTopic;
            }
        } else {
            ls.ocm.broadcast("라이어를 찾아내지 못했습니다.\n Liar: " + liar);
        }
        if (liarWins(liar, voteId, topic, liarTopic)) {
            ls.ocm.broadcast("라이어승리");
            result("resultliarWin");
        } else if (liarTopic.equals("10초초과")) {
            ls.ocm.broadcast("라이어가 제한시간에 제시어를 입력하지 못했습니다.");
            ls.ocm.broadcast("라이어패배");
            result("resultliarLose");
        } else {
            ls.ocm.broadcast("라이어가 제시어를 맞히지 못했습니다." +
                    "\n라이어 패배");
            ls.ocm.broadcast(" 제시어 : " + topic + "\n라이어가 입력한 제시어 : " + liarTopic);
            result("resultliarLose");
        }
    }

    // 지목이 빗나가면 라이어 승, 지목된 라이어가 제시어를 맞혀도 라이어 승이다.
    static boolean liarWins(String liar, String voteId, String topic, String liarTopic) {
        return !liar.equals(voteId) || liarTopic.equals(topic);
    }

    void result(String str) {
        gm(str);
    }
    void gm(String str) {
        ls.ocm.broadcast("gm" + str);
    }

}