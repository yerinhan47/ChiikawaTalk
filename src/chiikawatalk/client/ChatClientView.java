package chiikawatalk.client;

import java.awt.*;

import java.awt.event.*;

import java.io.*;

import java.net.Socket;

import javax.swing.*;

import javax.swing.text.*;

import chiikawatalk.desktop.DesktopPetManager;

// 교수님 View 구조 유지: 소켓, ListenNetwork, Myaction, SendMessage, AppendText

public class ChatClientView extends JFrame {

    private final JPanel contentPane;

    private final CardLayout cards = new CardLayout();

    private final RoomListPanel roomList;

    private final FriendListPanel friendList;

    private final CardLayout homeLayout = new CardLayout();
    private final JPanel homePages = new JPanel(homeLayout);
    private final java.util.Map<String,String> characterIds = new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
    private JButton friendsNav, roomsNav;

    private final JTextField txtInput;

    private final String UserName;

    private final JButton btnSend;

    private final JButton btnEmoji;

    private final JButton btnLeave;

    private final ChatTimeline textArea;

    private final JLabel lblUserName;

    private final JLabel roomTitle;

    private final DefaultListModel<String> members = new DefaultListModel<>();
    private final java.util.List<String> memberNames = new java.util.ArrayList<>();

    private final DesktopPetManager petManager = new DesktopPetManager();

    private Socket socket;

    private DataInputStream dis;

    private DataOutputStream dos;

    private volatile boolean closed;

    // 화면 상태는 EDT에서만 수정

    private int currentRoomId = -1;

    private boolean serverError;

    public ChatClientView(String username, Socket connectedSocket, DataInputStream input, DataOutputStream output, ChatClientMain main) {

        UserName = username;

        setTitle("치이카와 톡 - " + username);

        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);

        setSize(760, 560);

        setLocationRelativeTo(main);

        setResizable(true);

        contentPane = new JPanel(cards);

        setContentPane(contentPane);

        friendList = new FriendListPanel(this, username);

        roomList = new RoomListPanel(this);

        homePages.add(friendList, "FRIENDS");
        homePages.add(roomList, "ROOMS");
        JPanel home = new JPanel(new BorderLayout(12,0));
        JPanel rail = new JPanel();
        rail.setLayout(new BoxLayout(rail, BoxLayout.Y_AXIS));
        rail.setBorder(BorderFactory.createEmptyBorder(16,10,16,10));
        JLabel logo = new JLabel(CharacterSelectDialog.loadIcon("characters/chiikawa.png",48));
        logo.setAlignmentX(Component.CENTER_ALIGNMENT); rail.add(logo);
        rail.add(Box.createVerticalStrut(22));
        friendsNav = new UITheme.Button("친구"); roomsNav = new UITheme.Button("채팅");
        JButton logout = new UITheme.Button("로그아웃");
        for (JButton b : new JButton[]{friendsNav, roomsNav, logout}) {
            b.setAlignmentX(Component.CENTER_ALIGNMENT); b.setMaximumSize(new Dimension(110,42));
        }
        friendsNav.addActionListener(e -> showHome(false));
        roomsNav.addActionListener(e -> showHome(true));
        logout.addActionListener(e -> { SendMessage("/exit"); closeSocket(); dispose(); });
        rail.add(friendsNav); rail.add(Box.createVerticalStrut(8)); rail.add(roomsNav);
        rail.add(Box.createVerticalGlue()); rail.add(logout);
        home.add(rail, BorderLayout.WEST); home.add(homePages, BorderLayout.CENTER);
        friendsNav.setBackground(UITheme.PINK);
        contentPane.add(home, "ROOMS");

        // 기존 채팅 GUI는 좌표 배치 유지, 참여자와 이모티콘 영역 추가

        JPanel chatPanel = new JPanel(null);

        roomTitle = new JLabel("채팅방");

        roomTitle.setBounds(12, 8, 300, 28);

        chatPanel.add(roomTitle);

        btnLeave = new UITheme.Button("방 나가기");

        btnLeave.setBounds(460, 8, 120, 28);

        chatPanel.add(btnLeave);
        // 목록으로 돌아가는 동작은 기존 /leave 명령을 유지한다.
        JButton back = new UITheme.Button("목록으로");
        back.setBounds(330, 8, 120, 28);
        back.addActionListener(e -> SendMessage("/leave"));
        chatPanel.add(back);

        textArea = new ChatTimeline();



        JScrollPane scrollPane = new JScrollPane(textArea);

        scrollPane.setBounds(12, 42, 412, 320);

        chatPanel.add(scrollPane);

        JLabel memberTitle = new JLabel("참여자 / 캐릭터");

        memberTitle.setBounds(435, 42, 155, 24);

        chatPanel.add(memberTitle);

        JList<String> memberList = new JList<>(members);
        JScrollPane memberPane = new JScrollPane(memberList);
        memberList.setFixedCellHeight(48);
        memberList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        // 렌더러는 스위치 모양을 그리고, 실제 클릭은 목록에서 처리한다.
        memberList.setCellRenderer((list,value,index,selected,focus) -> {
            JPanel row=new JPanel(new BorderLayout(5,0));
            row.setBackground(selected?UITheme.CREAM:UITheme.WHITE);
            row.setBorder(BorderFactory.createEmptyBorder(4,5,4,5));
            if(index>=0 && index<memberNames.size()) {
                String name=memberNames.get(index);
                boolean mine=name.equalsIgnoreCase(UserName);
                JLabel label=new JLabel(name+(mine?" (나)":""),UITheme.avatar(characterIds.get(name),30),JLabel.LEFT);
                label.setForeground(UITheme.INK); row.add(label,BorderLayout.CENTER);
                if(!mine) row.add(new UITheme.Switch("",petManager.isPetEnabled(name)),BorderLayout.EAST);
            }
            return row;
        });
        Runnable toggleSelected=()->{
            int i=memberList.getSelectedIndex();
            if(i<0 || i>=memberNames.size()) return;
            String name=memberNames.get(i);
            if(name.equalsIgnoreCase(UserName)) return;
            petManager.setPetEnabled(name,!petManager.isPetEnabled(name)); memberList.repaint();
        };
        memberList.addMouseListener(new java.awt.event.MouseAdapter(){
            public void mouseClicked(java.awt.event.MouseEvent e){
                int i=memberList.locationToIndex(e.getPoint());
                if(SwingUtilities.isLeftMouseButton(e) && i>=0 && memberList.getCellBounds(i,i).contains(e.getPoint()) && e.getX()>=memberList.getWidth()-52){memberList.setSelectedIndex(i);toggleSelected.run();}
            }
        });
        memberList.getInputMap().put(KeyStroke.getKeyStroke("SPACE"),"togglePet");
        memberList.getActionMap().put("togglePet",new AbstractAction(){public void actionPerformed(ActionEvent e){toggleSelected.run();}});
        JCheckBox soundToggle = new UITheme.Switch("알림음", true);
        soundToggle.setBounds(435, 300, 150, 28);
        soundToggle.addActionListener(e -> petManager.setSoundEnabled(soundToggle.isSelected()));
        JButton allPetToggle = new UITheme.Button("전체 숨김");
        allPetToggle.setBounds(435, 270, 150, 28);
        allPetToggle.addActionListener(e -> {
            boolean next = !petManager.isPetsVisible();
            petManager.setPetsVisible(next);
            allPetToggle.setText(next ? "전체 숨김" : "전체 표시");
            memberList.repaint();
        });
        chatPanel.add(allPetToggle);
        chatPanel.add(soundToggle);

        memberPane.setBounds(435, 70, 150, 196);

        chatPanel.add(memberPane);

        lblUserName = new JLabel(UITheme.avatar("CHIIKAWA",28));

        lblUserName.setBounds(12, 375, 83, 35);

        chatPanel.add(lblUserName);

        txtInput = new JTextField();

        txtInput.setBounds(95, 375, 330, 35);

        chatPanel.add(txtInput);

        btnEmoji = new UITheme.Button("이모티콘");

        btnEmoji.setBounds(432, 375, 85, 35);

        chatPanel.add(btnEmoji);

        btnSend = new UITheme.Button("전송");

        btnSend.setBounds(522, 375, 63, 35);

        chatPanel.add(btnSend);

        // 레이아웃 관리자로 창 크기에 맞춰 자동 배치한다.
        chatPanel.removeAll();
        chatPanel.setLayout(new BorderLayout(12, 12));
        chatPanel.setBorder(BorderFactory.createEmptyBorder(14,14,14,14));
        JPanel header = new JPanel(new BorderLayout(8,8));
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT,8,0));
        actions.add(back); actions.add(btnLeave);
        header.add(roomTitle, BorderLayout.CENTER); header.add(actions, BorderLayout.EAST);
        roomTitle.setFont(UITheme.FONT.deriveFont(Font.BOLD,18f));
        chatPanel.add(header, BorderLayout.NORTH);
        JPanel sidebar = new JPanel(new BorderLayout(6,8));
        sidebar.setPreferredSize(new Dimension(185, 0));
        sidebar.add(memberTitle, BorderLayout.NORTH); sidebar.add(memberPane, BorderLayout.CENTER);
        JPanel controls = new JPanel(new GridLayout(2,1,0,7));
        controls.add(allPetToggle); controls.add(soundToggle);
        sidebar.add(controls, BorderLayout.SOUTH);
        chatPanel.add(sidebar, BorderLayout.EAST); chatPanel.add(scrollPane, BorderLayout.CENTER);
        JPanel composer = new JPanel(new BorderLayout(8,0));
        JPanel sendActions = new JPanel(new FlowLayout(FlowLayout.RIGHT,6,0));
        sendActions.add(btnEmoji); sendActions.add(btnSend);
        composer.add(lblUserName, BorderLayout.WEST); composer.add(txtInput, BorderLayout.CENTER);
        composer.add(sendActions, BorderLayout.EAST); chatPanel.add(composer, BorderLayout.SOUTH);
        UITheme.apply(home); UITheme.apply(chatPanel); UITheme.primary(btnSend); btnLeave.setBackground(UITheme.PINK);
        rail.setBackground(UITheme.SAND);
        textArea.setBackground(UITheme.WHITE);
        UITheme.windowIcon(this);
        setMinimumSize(new Dimension(660,480));
        contentPane.add(chatPanel, "CHAT");

        cards.show(contentPane, "ROOMS");

        // 로그인 화면에서 인증을 마친 연결을 그대로 사용한다.

        try {

            socket = connectedSocket;

            dis = input;

            dos = output;

            Myaction action = new Myaction();

            btnSend.addActionListener(action);

            txtInput.addActionListener(action);

            btnEmoji.addActionListener(e -> chooseEmoji());

            btnLeave.addActionListener(e -> confirmQuitRoom(currentRoomId));

            addWindowListener(new WindowAdapter() {

                @Override public void windowClosed(WindowEvent e) {

                    closeSocket();
                    petManager.clear();

                    main.setVisible(true);

                }

            });

            // 데스크톱 펫은 채팅방 MEMBER 이벤트에서 생성

            ListenNetwork net = new ListenNetwork();

            net.start();

        } catch (RuntimeException e) {

            closeSocket(); dispose(); throw e;

        }

    }

    class ListenNetwork extends Thread {

        public void run() {

            try {

                while (true) {

                    String msg = dis.readUTF();

                    SwingUtilities.invokeLater(() -> handleMessage(msg));

                }

            } catch (IOException e) {

                if (!closed) SwingUtilities.invokeLater(() -> {

                    if (!serverError) showStatus("서버 연결 종료");

                });

            } finally {

                closeSocket();

                SwingUtilities.invokeLater(() -> {

                    btnSend.setEnabled(false); txtInput.setEnabled(false);

                    btnEmoji.setEnabled(false); btnLeave.setEnabled(false);

                    roomList.setConnected(false); friendList.setConnected(false);

                });

            }

        }

    }

    // 서버가 보낸 종류별 메시지를 GUI에 반영 (EDT)

    private void handleMessage(String msg) {

        if (msg.equals("FRIENDS") || msg.startsWith("FRIENDS\n")) {

            friendList.updateFriends(msg); return;

        }

        if (msg.equals("ROOMS") || msg.startsWith("ROOMS\n")) {

            serverError = false;

            roomList.updateRooms(msg); return;

        }

        String[] data = msg.split("\\|", 4);

        if (data.length < 2) return;

        try {

            switch (data[0]) {

                case "ERROR":

                    serverError = true;

                    showStatus(msg.substring(msg.indexOf('|') + 1)); break;

                case "INFO":

                    serverError = false;

                    showStatus(msg.substring(msg.indexOf('|') + 1)); break;

                case "JOINED":

                    if (data.length != 4) return;

                    serverError = false;

                    currentRoomId = Integer.parseInt(data[1]);

                    roomTitle.setText(data[2] + " / " + CharacterSelectDialog.characterName(data[3]));
                    lblUserName.setIcon(UITheme.avatar(data[3],28));

                    petManager.clear();
                    textArea.clear(); characterIds.clear(); characterIds.put(UserName, data[3]); memberNames.clear(); members.clear();

                    cards.show(contentPane, "CHAT");

                    txtInput.requestFocusInWindow(); break;

                case "LEFT":

                    if (Integer.parseInt(data[1]) != currentRoomId) return;

                    currentRoomId = -1; memberNames.clear(); members.clear();
                    petManager.clear();

                    petManager.hideBubbles();

                    showHome(true);

                    cards.show(contentPane, "ROOMS"); break;

                case "NOTICE":

                    if (data.length >= 3 && Integer.parseInt(data[1]) == currentRoomId)

                        AppendText("[안내] " + data[2] + "\n");

                    break;

                case "CHAT":

                    if (data.length == 4 && Integer.parseInt(data[1]) == currentRoomId) {

                        // 기존 채팅창에는 본인과 상대방의 메시지를 모두 표시
                        appendChat(data[2], data[3]);

                        // 상대방이 보낸 메시지만 데스크톱 펫 말풍선으로 표시
                        if (!data[2].equalsIgnoreCase(UserName)) {
                            petManager.showMessage(data[2], data[3]);
                        }
                    }

                    break;

                case "EMOJI":

                    if (data.length == 4 && Integer.parseInt(data[1]) == currentRoomId) {

                        AppendEmoji(data[2], data[3]);

                        if (!data[2].equalsIgnoreCase(UserName)) {
                            petManager.showEmoji(data[2], data[3]);
                        }
                    }

                    break;

                case "MEMBERS":

                    if (Integer.parseInt(data[1]) == currentRoomId) {
                        memberNames.clear(); members.clear();
                        petManager.clearForRefresh();
                    }

                    break;

                case "MEMBER":

                    if (data.length == 4 && Integer.parseInt(data[1]) == currentRoomId) {
                        characterIds.put(data[2], data[3]);
                        memberNames.add(data[2]);
                        members.addElement(data[2] + " / " + CharacterSelectDialog.characterName(data[3]));
                        if (!data[2].equalsIgnoreCase(UserName)) {
                            petManager.ensurePet(data[2], data[3]);
                        }
                    }

                    break;

                default: AppendText(msg + "\n");

            }

        } catch (NumberFormatException ignored) { }

    }

    class Myaction implements ActionListener {

        @Override public void actionPerformed(ActionEvent e) {

            if (e.getSource() == btnSend || e.getSource() == txtInput) {

                String msg = txtInput.getText().trim();

                if (msg.isEmpty()) return;

                if (msg.length() > 1000) { showStatus("메시지는 최대 1000글자입니다."); return; }

                if ("/exit".equalsIgnoreCase(msg)) {

                    SendMessage("/exit"); closeSocket(); dispose(); return;

                }

                // /로 시작하는 일반 문장도 명령어로 오인되지 않도록 /chat 사용

                SendMessage("/chat " + msg);

                txtInput.setText(""); txtInput.requestFocusInWindow();

            }

        }

    }

    private void chooseEmoji() {

        String[] ids = {"chiikawa_happy", "hachiware_love", "usagi_surprise"};

        String[] names = {"치이카와 슬픔", "하치와레 기쁨", "우사기 하트"};

        JDialog dialog = new JDialog(this, "이모티콘 선택", true);

        JPanel panel = new JPanel(new GridLayout(1, 3, 8, 8));

        panel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        for (int i = 0; i < ids.length; i++) {

            final String id = ids[i];

            JButton button = new UITheme.Button(names[i], CharacterSelectDialog.loadIcon("emoticons/" + id + ".png", 72));

            button.setHorizontalTextPosition(SwingConstants.CENTER);

            button.setVerticalTextPosition(SwingConstants.BOTTOM);

            button.addActionListener(e -> { SendMessage("/emoji " + id); dialog.dispose(); });

            panel.add(button);

        }

        UITheme.apply(panel); dialog.add(panel); dialog.pack(); dialog.setLocationRelativeTo(this); dialog.setVisible(true);

    }

    // JTextArea 대신 JTextPane: 텍스트와 이미지 출력

    // 기존 JTextPane을 유지하면서 내 메시지와 상대 메시지를 구분한다.
    private void showHome(boolean rooms) {
        homeLayout.show(homePages, rooms ? "ROOMS" : "FRIENDS");
        friendsNav.setBackground(rooms ? UITheme.WHITE : UITheme.PINK);
        roomsNav.setBackground(rooms ? UITheme.PINK : UITheme.WHITE);
        if (rooms) SendMessage("/rooms");
    }

    private void appendChat(String sender, String message) {
        textArea.message(sender, message, null, sender.equalsIgnoreCase(UserName), characterIds.get(sender));
    }
    public void AppendText(String msg) {
        if (!SwingUtilities.isEventDispatchThread()) {
            SwingUtilities.invokeLater(() -> AppendText(msg)); return;
        }
        textArea.notice(msg.trim());
    }
    private void AppendEmoji(String nickname, String id) {
        ImageIcon icon = CharacterSelectDialog.loadIcon("emoticons/" + id + ".png",64);
        textArea.message(nickname, icon == null ? "[" + id + "]" : "", icon,
                nickname.equalsIgnoreCase(UserName), characterIds.get(nickname));
    }

    // 서버의 탈퇴 성공 응답을 받은 후 기존 LEFT/ROOMS 처리로 화면을 갱신한다.
    void confirmQuitRoom(int roomId) {
        if (closed || roomId < 0) return;
        int answer = JOptionPane.showConfirmDialog(this,
            "채팅방에서 나가시겠습니까?\n다시 입장할 수 없으며 남은 인원이 1명 이하이면 방이 삭제됩니다.",
            "채팅방 나가기", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (answer == JOptionPane.YES_OPTION) SendMessage("/quitroom " + roomId);
    }

    private void showStatus(String msg) {

        if (currentRoomId == -1) { roomList.setStatus(msg); friendList.setStatus(msg); }

        else AppendText("[안내] " + msg + "\n");

    }

    java.util.List<String> getFriendNames() { return friendList.getFriendNames(); }

    public void SendMessage(String msg) {

        if (closed) return;

        try { dos.writeUTF(msg); dos.flush(); }

        catch (IOException e) {

            showStatus("메시지 전송 실패"); closeSocket();

            petManager.hideBubbles();
            btnSend.setEnabled(false); txtInput.setEnabled(false);

            btnEmoji.setEnabled(false); btnLeave.setEnabled(false); roomList.setConnected(false); friendList.setConnected(false);

        }

    }

    private void closeSocket() {

        closed = true;
        petManager.clear();

        if (socket != null) try { socket.close(); } catch (IOException ignored) { }

    }

}
