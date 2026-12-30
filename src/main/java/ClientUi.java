

import javax.swing.*;
import java.awt.*;

class ClientUi extends JFrame {
    LoginUi ui;
    String id, ip, port;
    ////////////////////////////////////// 클라유아이 멤버↓
    JTextArea ta = new JTextArea() {
        public void paintComponent(final Graphics g) {
            ImageIcon imageIcon = new ImageIcon("chat_background.jpg");
            Rectangle rect = getVisibleRect();
            g.drawImage(imageIcon.getImage(), rect.x, rect.y, rect.width, rect.height, null);
            setOpaque(false);
            super.paintComponent(g);
        }
    };
    JTextField topicTf, timeTf, chatTf;
    JScrollPane sp;
    JPanel tfP, taP, northP, chatP;
    JPanel p1, p2;
    RoundedButton endBtn = new RoundedButton("서버 나가기");
    Container cp;
    Font f = new Font("맑은 고딕", Font.BOLD, 20);
    Font f2 = new Font("맑은 고딕", Font.PLAIN, 20);
    ClientUi(LoginUi ui) {
        try {
            this.ui = ui;
            this.id = ui.id;
            this.ip = ui.ip;
            this.port = String.valueOf(ui.port);
            System.out.println("Cui의: " + ip + port + id);
            init();
            setUi();
            new Client(this);                               //액션리스너 삽입
        } catch (Exception e) {

        }
    }


    void setUi() {
        setVisible(true);
        setTitle(id + "(으)로 채팅중..(ip: " + ip + ", port: " + port + ")");
        setSize(900, 750);
        setResizable(false);
        setLocationRelativeTo(null);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
    }


    void init() {



        cp = getContentPane();
        cp.setLayout(new BorderLayout());                                             //cp

        northP = new JPanel(new BorderLayout());
        tfP = new ImagePanel("pBack.png");
        topicTf = new JTextField(10);
        topicTf.setEnabled(false);
        topicTf.setFont(f);
        topicTf.setDisabledTextColor(Color.black);

        JPanel topicP = new JPanel(new BorderLayout());
        topicP.add(topicTf, BorderLayout.EAST);
        timeTf = new JTextField(10);
        timeTf.setEnabled(false);
        timeTf.setFont(f);
        timeTf.setDisabledTextColor(Color.black);
        JPanel selectP = new JPanel(new BorderLayout());
        selectP.add(timeTf, BorderLayout.WEST);
        tfP.add(topicP);
        tfP.add(selectP);
        northP.add(tfP, BorderLayout.SOUTH);
        cp.add(northP, BorderLayout.NORTH);                                      //northP

        chatP = new ImagePanel("chat_background.jpg");
        chatTf = new JTextField(30);
        chatTf.setFont(f2);
        chatTf.setBorder(javax.swing.BorderFactory.createEmptyBorder());
        chatP.add(chatTf);
        chatP.add(endBtn);
        cp.add(chatP, BorderLayout.SOUTH);                                               //chatTf


        p1 = new JPanel(new BorderLayout());
        JLabel lb =new JLabel(new ImageIcon(getClass().getResource("side_panel.png")));
        //사이드패널
        p1.add(lb);
        p1.setPreferredSize(new Dimension(150, 600));
        p2 = new JPanel(new BorderLayout());
        p2.setPreferredSize(new Dimension(150, 600));
        lb =new JLabel(new ImageIcon(getClass().getResource("side_panel.png")));
        p2.add(lb);
        //사이드패널 끝

        taP = new JPanel(new BorderLayout());
        taP.add(ta, BorderLayout.CENTER);
        sp = new JScrollPane(ta, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        //cp
        sp.getVerticalScrollBar().setValue(sp.getVerticalScrollBar().getMaximum());
        taP.add(sp);                                                                            //ta패널


        ta.setLineWrap(true);
        ta.setEnabled(false);
        ta.setDisabledTextColor(new Color(200,150,100));
        ta.setFont(new Font("맑은 고딕",Font.BOLD,20));
        cp.add(taP, BorderLayout.CENTER);
        cp.add(p1, BorderLayout.WEST);
        cp.add(p2, BorderLayout.EAST);
    }

}
