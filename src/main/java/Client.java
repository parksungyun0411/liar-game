

import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.net.Socket;
import java.util.*;
import java.io.*;
import java.lang.*;
import java.util.Timer;


class Client implements Runnable, ActionListener {
    String id, ip;
    int port = 0;
    InputStream is;
    OutputStream os;
    DataInputStream dis;
    DataOutputStream dos;
    Socket s;
    LoginUi ui;
    Vector<String> idList = new Vector<>();
    String lsnMsg, spkMsg;
    ClientUi cui;
    JFrame frame;
    Thread listenTh;
    Thread chatTimeTh;
    VoteDialog voteDialog; // 열려 있는 투표 창. 이벤트 스레드에서만 쓴다
    volatile boolean left; // 나가기 버튼으로 이미 로그인 화면에 돌아갔다
    Action enter = new AbstractAction() {
        @Override
        public void actionPerformed(ActionEvent e) {
            spkMsg = cui.chatTf.getText();
            spkMsg = spkMsg.trim();
            speak("chat" + spkMsg);
            cui.chatTf.setText(null);
        }
    };
    Action enter2 = new AbstractAction() {
        @Override
        public void actionPerformed(ActionEvent e) {
            spkMsg = cui.chatTf.getText();
            spkMsg = spkMsg.trim();
            speak("chat" + spkMsg);
            cui.chatTf.setText(null);
            cui.chatTf.setEnabled(false);
            cui.chatTf.removeActionListener(enter2);
        }
    };
    Action enter3 = new AbstractAction() {
        @Override
        public void actionPerformed(ActionEvent e) {
            spkMsg = cui.chatTf.getText();
            spkMsg = spkMsg.trim();
            speak("chat" + spkMsg);
            speak("liarTopic" + spkMsg);
            cui.chatTf.setText(null);
            cui.chatTf.setEnabled(false);
            cui.chatTf.removeActionListener(enter3);
        }
    };

    Client(ClientUi cui) {
        this.cui = cui;
        this.ui = cui.ui;
        this.ip = cui.ip;
        this.port = Integer.parseInt(cui.port);
        this.id = cui.id;
        this.frame = cui;
        try {
            System.out.println(id + ip + port);
            s = new Socket(ip, port);
            is = s.getInputStream();
            os = s.getOutputStream();
            dis = new DataInputStream(is);
            dos = new DataOutputStream(os);
            System.out.println("연결");
            act();
            dos.writeUTF(id);
            String ent = dis.readUTF();
            System.out.println(ent);
            if (ent.equals("falsefull")) {
                JOptionPane.showMessageDialog(null, "해당 서버의 인원이 가득 찼습니다", "인원 초과", 0);
                reLogin();
            } else if (ent.equals("falseid")) {
                JOptionPane.showMessageDialog(null, "중복된 아이디가 있습니다.", "ID중복", 0);
                reLogin();
            } else if (ent.equals("falsename")) {
                JOptionPane.showMessageDialog(null, "닉네임은 한글·영문·숫자 1~10자로 정해야 하고, gm으로 시작할 수 없습니다.", "닉네임 오류", 0);
                reLogin();
            } else if (ent.equals("3초후")) {
                JOptionPane.showMessageDialog(null, "해당 서버의 게임이 시작되었습니다.", "게임 시작", 0);
                reLogin();
            } else {
                listenTh = new Thread(this);
                listenTh.start();
            }
        } catch (IOException ie) {
            System.out.println("Client ie: " + ie);
            JOptionPane.showMessageDialog(null, "아이피 또는 포트가 올바르지 않습니다.", "연결 오류", 0);
            reLogin();
        }
    }


    String protocol() throws IOException {
        if (lsnMsg.startsWith(id + ">>") & !lsnMsg.startsWith(id + " ")) {
            lsnMsg = "나 " + lsnMsg.substring(id.length());
            return lsnMsg;
        } else if (lsnMsg.equals("gmkicked")) {
            s.close();
            JOptionPane.showMessageDialog(null, "관리자에 의해 강퇴당하셨습니다.", "강퇴", 0);
            return "exit";
        } else if (lsnMsg.startsWith("gm")) {
            lsnMsg = lsnMsg.substring(2);
            fromGm(lsnMsg);
            return null;
        }   else {
            return lsnMsg;
        }
    }

    void act() {

        cui.chatTf.addActionListener(enter);
        cui.endBtn.addActionListener(this);

    }

    void fromGm(String lsnMsg) {

        if (lsnMsg.startsWith("liar:")) {
            cui.setTitle(id + "(으)로 게임중..(ip: " + ip + ", port: " + port + ")");
            cui.topicTf.setFont(new Font("맑은 고딕", Font.BOLD, 16));
            cui.topicTf.setText("당신은 라이어입니다");
        } else if (lsnMsg.startsWith("topic:")) {
            cui.setTitle(id + "(으)로 게임중..(ip: " + ip + ", port: " + port + ")");
            cui.topicTf.setText(lsnMsg.substring(6));
        } else if (lsnMsg.startsWith("채팅락")) {
            cui.chatTf.setEnabled(false);
        } else if (lsnMsg.startsWith("채팅언락")) {
            if (lsnMsg.substring(4).equals(id)) {
                printTimer(cui.timeTf, 10);
                cui.ta.append("상단 제한시간안에 제시어에 대해 설명해주세요.\n");
                cui.chatTf.setEnabled(true);
                chatTimeTh = new Thread(this);
                chatTimeTh.start();
                cui.chatTf.removeActionListener(enter);
                cui.chatTf.addActionListener(enter2);
            }
        } else if (lsnMsg.startsWith("votecom")) {
            if (lsnMsg.substring(7).equals(id)) {
                printTimer(cui.timeTf, 10);
                cui.ta.append("10초안에 제시어를 추리하여 입력해주세요.\n");
                cui.chatTf.setEnabled(true);
                chatTimeTh = new Thread(this);
                chatTimeTh.start();
                cui.chatTf.removeActionListener(enter2);
                cui.chatTf.addActionListener(enter3);
            }
        } else if (lsnMsg.startsWith("올언락")) {
            synchronized (this) {
                if (chatTimeTh != null) chatTimeTh.interrupt();
                chatTimeTh = null;
                cui.chatTf.setEnabled(true);
            }
            cui.chatTf.setText("");
            cui.topicTf.setText("");
            cui.timeTf.setText("");
            cui.chatTf.removeActionListener(enter2);
            cui.chatTf.removeActionListener(enter3);
            cui.chatTf.addActionListener(enter);
            idList.removeAllElements();
            cui.setTitle(id + "(으)로 채팅중..(ip: " + ip + ", port: " + port + ")");
        } else if (lsnMsg.startsWith("list")) {
            idList.add(lsnMsg.substring(4));
        } else if (lsnMsg.startsWith("voteend")) {
            SwingUtilities.invokeLater(this::closeVote);
        } else if (lsnMsg.startsWith("vote")) {
            Vector<String> candidates = new Vector<>(idList);
            SwingUtilities.invokeLater(() -> openVote(candidates)); // 수신 스레드는 창을 기다리지 않는다
        } else if (lsnMsg.startsWith("result")) {
            lsnMsg = lsnMsg.substring(6);
            new Result(this, lsnMsg);
        }

    }

    void openVote(Vector<String> candidates) {
        voteDialog = new VoteDialog(this, candidates);
        String vote = voteDialog.getResult(); // 창이 닫힐 때까지 다른 이벤트를 처리하며 기다린다
        if (voteDialog == null) return; // 서버가 투표를 마감했다
        voteDialog = null;
        speak("cVote" + (vote == null ? "" : vote)); // 이름이 없으면 기권이다
    }

    void closeVote() {
        if (voteDialog == null) return;
        voteDialog.dispose();
        voteDialog = null;
    }

    @Override
    public void actionPerformed(ActionEvent e) {

        if (e.getSource().equals(cui.endBtn)) {
            left = true; // 소켓을 닫기 전에 표시해야 수신 스레드가 끊김 안내를 띄우지 않는다
            try {
                s.close();
            } catch (IOException ioException) {
                ioException.printStackTrace();
            }
            cui.dispose();
            ui.reopen();
        }
    }

    void reLogin() {

        cui.dispose();
        cui.ui.reopen();
        cui.ui.clientBTn.doClick();

    }

    void speak(String str) {
        try {
            dos.writeUTF(str);
            dos.flush();
        } catch (IOException ie) {
            System.out.println("speak() ie: " + ie);
        }
    }

    @Override
    public void run() {
        if (Thread.currentThread().equals(listenTh)) {
            while (true) {
                String msg = null;
                msg = listen();
                if (msg != null) {
                    if (msg.equals("exit")) {
                        System.out.println("exit");
                        closeAll();
                        break;
                    } else {
                        cui.ta.append(msg + "\n");
                        cui.sp.getVerticalScrollBar().setValue(cui.sp.getVerticalScrollBar().getMaximum());
                    }
                }
            }
        }
        if (Thread.currentThread().equals(chatTimeTh)) {
            try {
                Thread.currentThread().sleep(10000);
            } catch (InterruptedException e) {
                return;
            }
            synchronized (this) { // 막 풀린 채팅을 다시 잠그지 않게 한다
                if (Thread.currentThread().equals(chatTimeTh)) cui.chatTf.setEnabled(false);
            }
        }
    }

    String listen() {
        lsnMsg = "";
        try {
            lsnMsg = dis.readUTF();
            return protocol();
        } catch (IOException ie) {
            System.out.println(ie);
            if (!left) JOptionPane.showMessageDialog(null, "서버와 연결이 끊겼습니다.");
            return "exit";
        }

    }

    void printTimer(JTextField tf, int i) {

        long startTime = System.currentTimeMillis();
        long endTime = startTime + (i * 1000);
        final String[] time = new String[1];
        Timer timer = new Timer();
        TimerTask timerTask = new TimerTask() {

            @Override
            public void run() {

                long currentTime = System.currentTimeMillis();
                long leftTime = endTime - currentTime;
                long leftSeconds = (leftTime + 999) / 1000; // 9.99초 남았을 때 9초가 아니라 10초로 올린다
                if (leftSeconds <= 0) {
                    tf.setText("");
                    timer.cancel();
                    return;
                }
                tf.setText(leftSeconds + "초");

            }

        };
        timer.scheduleAtFixedRate(timerTask, 0, 1000);
    }

    void closeAll() {
        try {
            if (dis != null) dis.close();
            if (dos != null) dos.close();
            if (is != null) is.close();
            if (os != null) os.close();
            if (s != null) s.close();
            if (left) return;
            cui.dispose();
            cui.ui.reopen();
        } catch (IOException ie) {
        }
    }
}