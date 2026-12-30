

import javax.swing.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.io.*;
import java.net.*;
import java.util.*;

class LiarServer extends Thread implements ActionListener {
    ServerSocket ss;
    int port = 3000;
    String portN;
    Vector<OneClientModul> v = new Vector<OneClientModul>();
    OneClientModul ocm;
    Thread gameThread = new Thread();
    Thread serverThread;
    ServerUi sui;
    String msg;
    String liarTopic = "10초초과";
    VoteBox voteBox;
    boolean voting;
    String guesser; // 제시어를 추리할 차례인 라이어. 추리 시간이 아니면 null

    LiarServer(ServerUi sui) {
        try {
            this.sui = sui;
            this.portN = sui.ui.port;
            port = Integer.parseInt(portN);
            ss = new ServerSocket(port);
            sui.setTitle("ip: " + InetAddress.getLocalHost().getHostAddress() + ", port: " + port + " 서버관리자");
        } catch (IOException | IllegalArgumentException e) {
            e.printStackTrace();
        }
        if (ss == null) {
            JOptionPane.showMessageDialog(null, portN + "번 포트로 서버를 열 수 없습니다. 이미 사용 중인 포트인지 확인해주세요.", "서버 생성 오류", 0);
            sui.dispose();
            sui.ui.reopen();
            return;
        }
        serverThread = new Thread(this);
        serverThread.start();
        this.sui = sui;
        act();
    }


    void kick() {
        String banId = String.valueOf(sui.idBox.getSelectedItem());
        for (OneClientModul ocm : new ArrayList<>(v)) {
            if (ocm.chatId.equals(banId)) {
                ocm.send("gmkicked");
                v.remove(ocm);
                ocm.broadcast(ocm.chatId + "님이 강퇴당했습니다..");
                ocm.closeAll();
                break;
            }
        }
    }

    @Override
    public void run() {
        if (currentThread().equals(serverThread)) {
            try {
                while (true) {
                    new OneClientModul(this, ss.accept()).start();
                }
            } catch (IOException ie) {
                pln(port + "번 포트 사용중.");
            } finally {
                try {
                    if (ss != null) ss.close();
                    System.out.println("서버다운");
                } catch (IOException ie) {
                }
            }
        }
        if (currentThread().equals(gameThread)) {
            try {
                if (v.size() != 0) {
                    ocm.broadcast("3초후 게임을 시작합니다.");
                    sleep(1000);
                    ocm.broadcast("2초후 게임을 시작합니다.");
                    sleep(1000);
                    ocm.broadcast("1초후 게임을 시작합니다.");
                    sleep(1000);
                    liarTopic = "10초초과";
                    new GameManager(this);
                }
            } catch (InterruptedException e) {
                e.printStackTrace();
            } finally {
                sui.startBtn.setEnabled(true); // 게임이 예외로 끝나도 다시 시작할 수 있게 한다
            }
        }
    }

    List<String> connectedIds() {
        List<String> ids = new ArrayList<>();
        for (OneClientModul ocm : new ArrayList<>(v)) { // 순회 중 입퇴장과 겹치지 않게 복사한다
            ids.add(ocm.chatId);
        }
        return ids;
    }

    void sleepTh(int i) {
        try {
            currentThread().sleep(i * 1000);
        } catch (InterruptedException e) {
        }
    }


    void act() {
        Action enter = new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                msg = sui.chatTf.getText();
                msg = msg.trim();
                msg = "관리자 >> " + msg;
                sui.chatTf.setText(null);
                if (v.size() != 0) {
                    ocm.broadcast(msg);
                } else {
                    sui.ta.append("서버에 인원이 없습니다.\n");
                }
            }
        };
        sui.chatTf.addActionListener(enter);
        sui.banBtn.addActionListener(this);
        sui.startBtn.addActionListener(this);
        sui.endBtn.addActionListener(this);
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        if (e.getSource().equals(sui.banBtn)) {
            kick();
        }
        if (e.getSource().equals(sui.startBtn)) {
            if (v.size() != 0) {
                sui.startBtn.setEnabled(false);
                gameThread = new Thread(this);
                gameThread.start();
            }
        }
        if (e.getSource().equals(sui.endBtn)) {

            System.exit(0);

        }
    }

    void pln(String str) {
        System.out.println(str);
    }

    void p(String str) {
        System.out.print(str);
    }
}                                                                                               //라이어서버


class OneClientModul extends Thread {                                                           //원클모듈
    LiarServer ls;
    Socket s;
    InputStream is;
    OutputStream os;
    DataInputStream dis;
    DataOutputStream dos;
    String chatId;
    ServerUi sui;

    OneClientModul(LiarServer ls, Socket s) {
        this.ls = ls;
        this.s = s;
        this.sui = ls.sui;
        try {
            is = s.getInputStream();
            os = s.getOutputStream();
            dis = new DataInputStream(is);
            dos = new DataOutputStream(os);
        } catch (IOException ie) {
        }
    }

    public void run() {
        if (enter()) {
            sui.idBox.addItem(chatId);
            listen();
        } else {
            closeAll();
        }
    }

    // 닉네임을 받아 입장시킨다. 거부하거나 5초 안에 닉네임이 오지 않으면 false
    boolean enter() {
        try {
            s.setSoTimeout(5000);
            chatId = dis.readUTF();
            s.setSoTimeout(0);
            synchronized (ls) { // 동시에 들어온 접속이 인원 상한이나 중복 검사를 같이 통과하지 않게 한다
                String answer = "true";
                if (ls.v.size() >= 8) {
                    answer = "falsefull";
                } else if (ls.gameThread.isAlive()) {
                    answer = "3초후";
                } else if (ls.connectedIds().contains(chatId)) {
                    answer = "falseid";
                } else if (!chatId.matches("[가-힣A-Za-z0-9]{1,10}") || chatId.startsWith("gm")) {
                    answer = "falsename";
                }
                dos.writeUTF(answer);
                if (!answer.equals("true")) return false;
                ls.ocm = this;
                ls.v.add(this);
                return true;
            }
        } catch (IOException ie) {
            return false;
        }
    }

    void listen() {
        String msg = "";
        int i;
        try {
            broadcast(chatId + " 님이 입장하셨습니다. (현재 인원: " + ls.v.size() + "명)");
            while (true) {
                msg = dis.readUTF();
                if (msg.startsWith("liarTopic")) {
                    synchronized (ls) {
                        if (chatId.equals(ls.guesser)) {
                            ls.liarTopic = msg.substring(9);
                            ls.guesser = null; // 추리는 한 번만 받는다
                        }
                    }
                } else if (msg.startsWith("cVote")) {
                    synchronized (ls) {
                        if (ls.voting && ls.voteBox.add(chatId, msg.substring(5))
                                && ls.voteBox.isComplete(ls.connectedIds())) {
                            ls.gameThread.interrupt();
                        }
                    }
                } else if (msg.startsWith("chat")) {
                    broadcast(chatId + ">> " + msg.substring(4));
                }
            }
        } catch (IOException ie) {
            ls.v.remove(this);
            broadcast(chatId + " 님이 퇴장하셨습니다. (현재 인원: " + ls.v.size() + "명)");
            ls.sui.idBox.removeItem(chatId);
        } finally {
            closeAll();
        }
    }

    // 여러 수신 스레드와 게임 스레드가 함께 부른다. 한 메시지를 다 쓸 때까지 다른 메시지가 끼어들지 않게 한다
    synchronized void send(String msg) {
        try {
            dos.writeUTF(msg);
            dos.flush();
        } catch (IOException ie) {
        }
    }

    void broadcast(String msg) {
        for (OneClientModul ocm : new ArrayList<>(ls.v)) { // 순회 중 입퇴장과 겹치지 않게 복사한다
            ocm.send(msg);
        }
        if (msg.startsWith("gm")) {
            msg = msg.substring(2);
            sui.ta.append(msg + "\n");
            sui.sp.getVerticalScrollBar().setValue(sui.sp.getVerticalScrollBar().getMaximum());
        } else sui.ta.append(msg + "\n");
        sui.sp.getVerticalScrollBar().setValue(sui.sp.getVerticalScrollBar().getMaximum());
    }

    void closeAll() {
        try {
            if (dis != null) dis.close();
            if (dos != null) dos.close();
            if (is != null) is.close();
            if (os != null) os.close();
            if (s != null) s.close();
        } catch (IOException ie) {
        }
    }
}