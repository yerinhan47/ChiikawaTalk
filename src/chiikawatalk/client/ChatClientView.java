package chiikawatalk.client;

import java.awt.*;

import java.awt.event.*;

import java.io.*;

import java.net.Socket;
import java.util.Map;
import java.util.TreeMap;

import javax.swing.*;

import javax.swing.text.*;

import chiikawatalk.desktop.DesktopPetManager;

// 교수님 View 구조 유지: 소켓, ListenNetwork, Myaction, SendMessage, AppendText

public class ChatClientView extends JFrame {

    private final JPanel contentPane;

    private final CardLayout cards = new CardLayout();

    private final RoomListPanel roomList;

    private final FriendListPanel friendList;

    private final JTabbedPane homeTabs = new JTabbedPane();

    private final JTextField txtInput;

    private final String UserName;

    private final JButton btnSend;

    private final JButton btnEmoji;

    private final JButton btnLeave;

    private final JTextPane textArea;

    private final JLabel lblUserName;

    private final JLabel roomTitle;

    // 참여자마다 독립적인 데스크톱 펫 ON/OFF 버튼을 표시한다.
    private final JPanel memberControlsPanel = new JPanel();
    private final Map<String, MemberPetControl> memberControls =
        new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
    private final Map<String, Boolean> previousPetStates =
        new TreeMap<>(String.CASE_INSENSITIVE_ORDER);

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

        setSize(620, 470);

        setLocationRelativeTo(main);

        setResizable(false);

        contentPane = new JPanel(cards);

        setContentPane(contentPane);

        friendList = new FriendListPanel(this, username);

        roomList = new RoomListPanel(this);

        homeTabs.addTab("친구", friendList);

        homeTabs.addTab("채팅", roomList);

        JButton logout = new JButton("로그아웃");

        logout.addActionListener(e -> { SendMessage("/exit"); closeSocket(); dispose(); });

        JPanel home = new JPanel(new BorderLayout());

        home.add(homeTabs, BorderLayout.CENTER);

        JPanel footer = new JPanel(new FlowLayout(FlowLayout.RIGHT));

        footer.add(logout); home.add(footer, BorderLayout.SOUTH);

        homeTabs.addChangeListener(e -> {

            if (homeTabs.getSelectedComponent() == roomList) SendMessage("/rooms");

        });

        contentPane.add(home, "ROOMS");

        // 기존 채팅 GUI는 좌표 배치 유지, 참여자와 이모티콘 영역 추가

        JPanel chatPanel = new JPanel(null);

        roomTitle = new JLabel("채팅방");

        roomTitle.setBounds(12, 8, 430, 28);

        chatPanel.add(roomTitle);

        btnLeave = new JButton("방 나가기");

        btnLeave.setBounds(460, 8, 120, 28);

        chatPanel.add(btnLeave);

        textArea = new JTextPane();

        textArea.setEditable(false);

        JScrollPane scrollPane = new JScrollPane(textArea);

        scrollPane.setBounds(12, 42, 412, 320);

        chatPanel.add(scrollPane);

        JLabel memberTitle = new JLabel("참여자 / 캐릭터");

        memberTitle.setBounds(435, 42, 155, 24);

        chatPanel.add(memberTitle);

        memberControlsPanel.setLayout(new BoxLayout(memberControlsPanel, BoxLayout.Y_AXIS));
        memberControlsPanel.setBorder(BorderFactory.createEmptyBorder(4, 3, 4, 3));
        JScrollPane memberPane = new JScrollPane(memberControlsPanel);
        memberPane.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        memberPane.getVerticalScrollBar().setUnitIncrement(12);
        memberPane.setBounds(435, 70, 150, 292);
        chatPanel.add(memberPane);

        lblUserName = new JLabel(username + ">");

        lblUserName.setBounds(12, 375, 83, 35);

        chatPanel.add(lblUserName);

        txtInput = new JTextField();

        txtInput.setBounds(95, 375, 330, 35);

        chatPanel.add(txtInput);

        btnEmoji = new JButton("이모티콘");

        btnEmoji.setBounds(432, 375, 85, 35);

        chatPanel.add(btnEmoji);

        btnSend = new JButton("Send");

        btnSend.setBounds(522, 375, 63, 35);

        chatPanel.add(btnSend);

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

            btnLeave.addActionListener(e -> SendMessage("/leave"));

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

                    resetMemberControls(false);
                    textArea.setText("");

                    cards.show(contentPane, "CHAT");

                    txtInput.requestFocusInWindow(); break;

                case "LEFT":

                    if (Integer.parseInt(data[1]) != currentRoomId) return;

                    currentRoomId = -1;
                    resetMemberControls(false);

                    homeTabs.setSelectedComponent(roomList);

                    cards.show(contentPane, "ROOMS"); break;

                case "NOTICE":

                    if (data.length >= 3 && Integer.parseInt(data[1]) == currentRoomId)

                        AppendText("[안내] " + data[2] + "\n");

                    break;

                case "CHAT":

                    if (data.length == 4 && Integer.parseInt(data[1]) == currentRoomId) {

                        // 기존 채팅창에는 본인과 상대방의 메시지를 모두 표시
                        AppendText(data[2] + " : " + data[3] + "\n");

                        // 상대방이 보낸 메시지만 데스크톱 펫 말풍선으로 표시
                        if (!data[2].equalsIgnoreCase(UserName)) {
                            petManager.showMessage(data[2], data[3]);
                        }
                    }

                    break;

                case "EMOJI":

                    if (data.length == 4 && Integer.parseInt(data[1]) == currentRoomId)

                        AppendEmoji(data[2], data[3]);

                    break;

                case "MEMBERS":

                    if (Integer.parseInt(data[1]) == currentRoomId) {
                        resetMemberControls(true);
                    }

                    break;

                case "MEMBER":

                    if (data.length == 4 && Integer.parseInt(data[1]) == currentRoomId) {
                        addMemberControl(data[2], data[3]);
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

        String[] names = {"치이카와 기쁨", "하치와레 하트", "우사기 놀람"};

        JDialog dialog = new JDialog(this, "이모티콘 선택", true);

        JPanel panel = new JPanel(new GridLayout(1, 3, 8, 8));

        panel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        for (int i = 0; i < ids.length; i++) {

            final String id = ids[i];

            JButton button = new JButton(names[i], CharacterSelectDialog.loadIcon("emoticons/" + id + ".png", 72));

            button.setHorizontalTextPosition(SwingConstants.CENTER);

            button.setVerticalTextPosition(SwingConstants.BOTTOM);

            button.addActionListener(e -> { SendMessage("/emoji " + id); dialog.dispose(); });

            panel.add(button);

        }

        dialog.add(panel); dialog.pack(); dialog.setLocationRelativeTo(this); dialog.setVisible(true);

    }

    // JTextArea 대신 JTextPane: 텍스트와 이미지 출력

    public void AppendText(String msg) {

        if (!SwingUtilities.isEventDispatchThread()) {

            SwingUtilities.invokeLater(() -> AppendText(msg)); return;

        }

        StyledDocument doc = textArea.getStyledDocument();

        try { doc.insertString(doc.getLength(), msg, null); }

        catch (BadLocationException e) { throw new IllegalStateException(e); }

        textArea.setCaretPosition(doc.getLength());

    }

    private void AppendEmoji(String nickname, String id) {

        AppendText(nickname + " : ");

        ImageIcon icon = CharacterSelectDialog.loadIcon("emoticons/" + id + ".png", 64);

        if (icon == null) { AppendText("[" + id + "]\n"); return; }

        textArea.setCaretPosition(textArea.getDocument().getLength());

        textArea.insertIcon(icon);

        AppendText("\n");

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

            btnEmoji.setEnabled(false); btnLeave.setEnabled(false);
            roomList.setConnected(false); friendList.setConnected(false);

        }

    }

    // 새로운 방에 입장하면 OFF로 초기화하고, 같은 방의 참여자 갱신 때는 설정을 기억한다.
    private void resetMemberControls(boolean keepExistingSettings) {
        previousPetStates.clear();
        if (keepExistingSettings) {
            for (Map.Entry<String, MemberPetControl> entry : memberControls.entrySet()) {
                previousPetStates.put(entry.getKey(), entry.getValue().enabled);
            }
        }

        petManager.clear();
        memberControls.clear();
        memberControlsPanel.removeAll();
        memberControlsPanel.revalidate();
        memberControlsPanel.repaint();
    }

    // MEMBER 한 명당 UI 행과 전용 펫 ON/OFF 버튼을 하나씩 생성한다.
    private void addMemberControl(String nickname, String characterId) {
        if (memberControls.containsKey(nickname)) return;

        boolean wasEnabled = previousPetStates.getOrDefault(nickname, false);
        MemberPetControl control = new MemberPetControl(nickname, characterId, wasEnabled);
        memberControls.put(nickname, control);

        JPanel row = new JPanel(new BorderLayout(2, 3));
        row.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(new Color(220, 220, 220)),
            BorderFactory.createEmptyBorder(3, 4, 3, 4)));
        row.setAlignmentX(Component.LEFT_ALIGNMENT);
        row.setPreferredSize(new Dimension(130, 61));
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 61));

        JLabel nameLabel = new JLabel(nickname + " / "
            + CharacterSelectDialog.characterName(characterId));
        nameLabel.setFont(nameLabel.getFont().deriveFont(11f));
        nameLabel.setToolTipText(nickname + " / "
            + CharacterSelectDialog.characterName(characterId));
        row.add(nameLabel, BorderLayout.NORTH);

        control.button.setFont(control.button.getFont().deriveFont(11f));
        updateMemberButton(control);
        control.button.addActionListener(e -> {
            control.enabled = !control.enabled;
            updateMemberButton(control);
            if (control.enabled) {
                // 이 사람의 캐릭터만 생성한다. 기존 펫의 이동 타이머는 자동으로 동작한다.
                petManager.addPet(control.nickname, control.characterId);
            } else {
                // 다른 사용자의 캐릭터에는 영향을 주지 않는다.
                petManager.removePet(control.nickname);
            }
        });
        row.add(control.button, BorderLayout.CENTER);
        memberControlsPanel.add(row);
        memberControlsPanel.revalidate();
        memberControlsPanel.repaint();

        // 같은 채팅방에서 사용자 목록만 갱신되었다면 이전 ON 상태를 복원한다.
        if (control.enabled) petManager.addPet(control.nickname, control.characterId);
    }

    private void updateMemberButton(MemberPetControl control) {
        control.button.setText(control.enabled ? "펫 끄기 (ON)" : "펫 켜기 (OFF)");
        control.button.setToolTipText(control.nickname + "의 데스크톱 펫 "
            + (control.enabled ? "숨기기" : "표시하기"));
    }

    private static final class MemberPetControl {
        final String nickname;
        final String characterId;
        final JButton button = new JButton();
        boolean enabled;

        MemberPetControl(String nickname, String characterId, boolean enabled) {
            this.nickname = nickname;
            this.characterId = characterId;
            this.enabled = enabled;
        }
    }

    private void closeSocket() {

        closed = true;
        petManager.clear();

        if (socket != null) try { socket.close(); } catch (IOException ignored) { }

    }

}
