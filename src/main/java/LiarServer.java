

import javax.swing.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.io.*;
import java.net.*;
import java.util.*;

class LiarServer extends Thread implements ActionListener {
    ServerSocket ss;
    Socket s;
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
        this.s = sui.s;
        act();
    }


    void kick() {
        String banId = String.valueOf(sui.idBox.getSelectedItem());
        for (OneClientModul ocm : v) {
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
                    s = ss.accept();
                    OutputStream os = s.getOutputStream();
                    DataOutputStream dos = new DataOutputStream(os);
                    if (v.size() == 8) {
                        dos.writeUTF("falsefull");
                        s.close();
                    } else if (gameThread.isAlive() == true) {
                        dos.writeUTF("true");
                        dos.writeUTF("3초후");
                    } else if (v.size() < 8) {
                        dos.writeUTF("true");
                        OneClientModul newOcm = new OneClientModul(this);
                        if (newOcm.joined) {
                            ocm = newOcm;
                            sui.idBox.addItem(ocm.chatId);
                            v.add(ocm);
                            ocm.start();
                        }
                    }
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
    boolean joined;

    OneClientModul(LiarServer ls) {
        this.ls = ls;
        this.s = ls.s;
        this.sui = ls.sui;
        try {
            is = s.getInputStream();
            os = s.getOutputStream();
            dis = new DataInputStream(is);
            dos = new DataOutputStream(os);
            chatId = dis.readUTF();
            if (chatId.equals("enterfalse")) {
                closeAll();
            } else {
                String enterId = chatId;
                Boolean checkId = true;
                for (OneClientModul ocm : ls.v) {
                    if (ocm.chatId.equals(enterId)) {
                        checkId = false;
                        continue;
                    }
                }
                if (checkId == false) {
                    dos.writeUTF("falseid");
                    closeAll();
                } else if (!enterId.matches("[가-힣A-Za-z0-9]{1,10}") || enterId.startsWith("gm")) {
                    dos.writeUTF("falsename");
                    closeAll();
                } else {
                    dos.writeUTF("true");
                    joined = true;
                }
            }
        } catch (IOException ie) {
        }
    }

    public void run() {
        listen();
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

    void send(String msg) {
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