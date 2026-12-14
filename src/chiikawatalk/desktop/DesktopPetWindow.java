package chiikawatalk.desktop;

import java.awt.Color;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.net.URL;
import javax.imageio.ImageIO;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JWindow;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import java.awt.FontMetrics;

/**
 * 이미지 한 장을 화면 위에 띄우고 좌우로 움직이는 독립된 투명 창.
 * 모든 메서드는 Swing EDT에서 호출한다.
 */
public class DesktopPetWindow extends JWindow {
    // 직렬화 버전 식별자.
    private static final long serialVersionUID = 1L;
    // 캐릭터 창의 가로 크기(픽셀).
    private static final int PET_WIDTH = 130;
    // 닉네임 영역을 포함한 창의 세로 크기.
    private static final int PET_HEIGHT = 154;
    // 캐릭터 이미지를 그릴 정사각형 크기.
    private static final int IMAGE_SIZE = 124;

    // 캐릭터 위에 표시할 사용자 닉네임.
    private final String nickname;
    // 캐릭터별 WAV 리소스 파일명.
    private final String soundFilename;
    // 음성 데이터를 메모리에 열어 반복 재생하는 Clip 객체.
    private javax.sound.sampled.Clip notificationClip;
    // 기본 캐릭터 이미지.
    private final BufferedImage petImage;
    // 기본 이미지와 추가 이미지로 구성한 애니메이션 프레임 배열.
    private final BufferedImage[] walkFrames;
    // 현재 표시할 프레임의 배열 인덱스.
    private int frameIndex = 0;
    // 프레임 전환 간격(밀리초).
    private static final int FRAME_DELAY = 150;
    // 이미지 전환용 Swing 타이머.
    private final Timer animationTimer;
    // 캐릭터 위치 이동용 Swing 타이머.
    private final Timer walkTimer;
    // 캐릭터 이미지와 닉네임을 직접 그리는 패널.
    private final PetCanvas canvas = new PetCanvas();
    // 캐릭터 제거 요청을 Manager에 전달할 콜백.
    private final Runnable onRemove;
    // 캐릭터 창과 별개로 표시하는 말풍선 창.
    private final JWindow bubble = new JWindow();
    // 채팅 메시지를 표시하는 텍스트 영역.
    private final Font bubbleFont = new Font("Malgun Gothic", Font.BOLD, 12);
    private java.util.List<String> bubbleLines = java.util.Collections.emptyList();
    // 이모티콘 말풍선에 표시할 이미지. 텍스트 말풍선일 때는 null이다.
    private BufferedImage bubbleEmojiImage;
    // 말풍선을 일정 시간 후 숨기는 타이머.
    private final Timer bubbleHideTimer;
    // 말풍선의 가로 및 세로 크기(픽셀).
    private static final int BUBBLE_WIDTH = 210;
    private static final int BUBBLE_HEIGHT = 160;
    private static final int MIN_BUBBLE_WIDTH = 120;
    private static final int MAX_BUBBLE_LINES = 3;

    // 35ms마다 이동하는 거리(픽셀). 대각선에서도 동일한 속도를 유지한다.
    private static final double WALK_SPEED = 2.0;
    private final java.util.Random random = new java.util.Random();
    private double velocityX, velocityY;
    // 소수점 이동량을 누적하여 정수 좌표 반올림에 따른 속도 차이를 줄인다.
    private double remainderX, remainderY;
    private int stepsUntilTurn = 0;
    // 상하 이동 중에는 마지막 좌우 방향을 유지한다.
    private boolean facingLeft = false;
    // 자동 이동 허용 여부.
    private boolean movementEnabled = true;
    // 마우스로 캐릭터를 끌고 있는지 나타내는 상태.
    private boolean dragging = false;
    // 클릭 위치와 창의 좌상단 사이의 상대 좌표.
    private Point dragOffset;

    // 캐릭터 이미지, 말풍선, 마우스 이벤트 및 타이머를 초기화한다.
    public DesktopPetWindow(String nickname, String characterId,
                            int slot, Runnable onRemove) throws IOException {
        this.nickname = nickname;
        this.onRemove = onRemove;
        // 캐릭터 ID를 PNG 파일명으로 변환하고 동일한 이름의 WAV 파일을 지정한다.
        String filename = imageFilename(characterId);
        soundFilename = filename.replace(".png", ".wav");
        // 확장자를 제외한 이름으로 추가 애니메이션 이미지를 불러온다.
        String baseName = filename.substring(0, filename.length() - 4);
        petImage = loadImage(filename);
        walkFrames = new BufferedImage[] {
            petImage, loadImage(baseName + "_1.png"), loadImage(baseName + "_2.png")
        };

        // 캐릭터별 말풍선 PNG를 불러온다. 누락 시 기본 말풍선으로 대체한다.
        URL bubbleUrl = getClass().getResource("/chiikawatalk/resources/bubbles/" + filename);
        BufferedImage loadedBubble = null;
        if (bubbleUrl != null) {
            try { loadedBubble = ImageIO.read(bubbleUrl); }
            catch (IOException ex) { System.err.println("말풍선 이미지 로딩 실패: " + filename); }
        }
        final BufferedImage bubbleImage = loadedBubble;
        // 투명 패널에 PNG를 먼저 그린 뒤 그 위에 채팅 텍스트를 표시한다.
        JPanel bubblePanel = new JPanel(null) {
            @Override protected void paintComponent(Graphics graphics) {
                super.paintComponent(graphics);
                Graphics2D g = (Graphics2D) graphics.create();
                try {
                    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                        RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                    if (bubbleImage != null) {
                        g.drawImage(bubbleImage, 0, 0, getWidth(), getHeight(), null);
                    } else {
                        g.setColor(new Color(255, 250, 225));
                        g.fillRoundRect(5, 5, getWidth()-10, getHeight()-10, 25, 25);
                    }
                    // 이모티콘 말풍선이면 이미지를 중앙에, 아니면 텍스트를 중앙에 그린다.
                    if (bubbleEmojiImage != null) {
                        int maxW = (int) Math.round(getWidth() * 0.52);
                        int maxH = (int) Math.round(getHeight() * 0.48);
                        double scale = Math.min((double) maxW / bubbleEmojiImage.getWidth(),
                                                (double) maxH / bubbleEmojiImage.getHeight());
                        scale = Math.min(scale, 1.0);
                        int drawW = Math.max(1, (int) Math.round(bubbleEmojiImage.getWidth() * scale));
                        int drawH = Math.max(1, (int) Math.round(bubbleEmojiImage.getHeight() * scale));
                        int x = (getWidth() - drawW) / 2;
                        int y = (getHeight() - drawH) / 2 + 4;
                        g.drawImage(bubbleEmojiImage, x, y, drawW, drawH, null);
                    } else {
                        g.setFont(bubbleFont);
                        g.setColor(new Color(65, 55, 45));
                        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                            RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                        FontMetrics fm = g.getFontMetrics();
                        int centerY = (int) Math.round(getHeight() * 0.54);
                        int y = centerY - bubbleLines.size() * fm.getHeight() / 2 + fm.getAscent();
                        for (String line : bubbleLines) {
                            g.drawString(line, (getWidth() - fm.stringWidth(line)) / 2, y);
                            y += fm.getHeight();
                        }
                    }
                } finally { g.dispose(); }
            }
        };
        bubblePanel.setOpaque(false);
        bubble.setBackground(new Color(0, 0, 0, 0));
        bubble.setContentPane(bubblePanel);
        bubble.setSize(MIN_BUBBLE_WIDTH, (int) Math.round(MIN_BUBBLE_WIDTH * (double) BUBBLE_HEIGHT / BUBBLE_WIDTH));
        // 말풍선을 항상 위에 표시하되 다른 프로그램의 입력 포커스를 빼앗지 않는다.
        bubble.setAlwaysOnTop(true);
        bubble.setFocusableWindowState(false);
        // 4초 뒤 말풍선을 숨긴다. 반복하지 않는 일회성 타이머다.
        bubbleHideTimer = new Timer(4000, e -> bubble.setVisible(false));
        bubbleHideTimer.setRepeats(false);

        // 알파값 0인 배경으로 투명 창을 만들고 항상 위에 표시한다.
        setBackground(new Color(0, 0, 0, 0));
        setAlwaysOnTop(true);
        setFocusableWindowState(false);
        // 직접 그리는 패널을 창에 연결하고 크기를 지정한다.
        setContentPane(canvas);
        setSize(PET_WIDTH, PET_HEIGHT);

        // 작업 표시줄 등을 제외한 사용 가능한 화면 영역을 가져온다.
        Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment()
            .getMaximumWindowBounds();
        // 왼쪽 여백 40px에 슬롯당 145px을 더해 초기 위치를 분산한다.
        int startX = screen.x + 40 + slot * 145;
        // 창의 오른쪽 끝이 화면 밖으로 나가지 않는 최대 X 좌표.
        int maxX = screen.x + Math.max(0, screen.width - PET_WIDTH);
        // 화면 아래에서 창 높이와 12px 여백을 뺀 초기 Y 좌표.
        int startY = screen.y + Math.max(0, screen.height - PET_HEIGHT - 12);
        // 초기 X가 최대값을 넘지 않도록 제한하여 창을 배치한다.
        setLocation(Math.min(startX, maxX), startY);

        // 마우스 클릭, 드래그, 버튼 해제를 하나의 어댑터에서 처리한다.
        MouseAdapter mouse = new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                // 팝업 메뉴가 열렸다면 일반 드래그 처리를 하지 않는다.
                if (maybeShowPopup(e)) return;
                // 왼쪽 버튼을 눌렀을 때 드래그를 시작하고 클릭 상대 좌표를 저장한다.
                if (SwingUtilities.isLeftMouseButton(e)) {
                    dragging = true;
                    dragOffset = e.getPoint();
                }
            }
            @Override
            public void mouseDragged(MouseEvent e) {
                // 드래그 중이 아니거나 클릭 좌표가 없으면 이동하지 않는다.
                if (!dragging || dragOffset == null) return;
                // 화면 절대 좌표에서 클릭 상대 좌표를 빼 창의 위치를 계산한다.
                Point cursor = e.getLocationOnScreen();
                setLocation(cursor.x - dragOffset.x, cursor.y - dragOffset.y);
                // 캐릭터 이동에 맞춰 말풍선도 이동시킨다.
                updateBubblePosition();
            }
            @Override
            public void mouseReleased(MouseEvent e) {
                if (maybeShowPopup(e)) return;
                // 드래그 종료 시 상태를 초기화하고 창을 화면 내부로 보정한다.
                if (dragging) {
                    dragging = false;
                    dragOffset = null;
                    keepInsideScreen();
                    // 드래그가 끝나면 새 방향으로 이동한다.
                    stepsUntilTurn = 0;
                }
            }
        };
        // 패널에 클릭 및 이동 이벤트 리스너를 등록한다.
        canvas.addMouseListener(mouse);
        canvas.addMouseMotionListener(mouse);
        canvas.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

        // 35ms마다 이동을 처리하고 말풍선 위치를 갱신한다.
        walkTimer = new Timer(35, e -> { walkOneStep(); updateBubblePosition(); });
        walkTimer.start();
        // 이동 중에만 프레임을 순환한다.
        animationTimer = new Timer(FRAME_DELAY, e -> {
            // 자동 이동 중이고 드래그하지 않으며 보이는 경우에만 프레임을 순환한다.
            if (movementEnabled && !dragging && isVisible()) {
                // 나머지 연산으로 마지막 프레임 다음에 첫 프레임으로 돌아간다.
                frameIndex = (frameIndex + 1) % walkFrames.length;
            } else {
                // 정지하거나 숨겨진 경우 기본 이미지로 돌아간다.
                frameIndex = 0;
            }
            // 변경된 프레임을 그리도록 Swing에 다시 그리기를 요청한다.
            canvas.repaint();
        });
        animationTimer.start();
    }

    // 캐릭터 ID를 대문자로 통일한 후 대응하는 이미지 파일명을 반환한다.
    private static String imageFilename(String characterId) {
        switch (characterId.toUpperCase(java.util.Locale.ROOT)) {
            case "CHIIKAWA": return "chiikawa.png";
            case "HACHIWARE": return "hachiware.png";
            case "USAGI": return "usagi.png";
            default: throw new IllegalArgumentException("지원하지 않는 캐릭터 ID: " + characterId);
        }
    }

    // 클래스패스의 캐릭터 PNG를 BufferedImage로 읽는다.
    private BufferedImage loadImage(String filename) throws IOException {
        URL imageUrl = DesktopPetWindow.class.getResource(
            "/chiikawatalk/resources/characters/" + filename);
        // 리소스가 없으면 IOException으로 호출자에게 알린다.
        if (imageUrl == null) throw new IOException("캐릭터 PNG를 찾을 수 없습니다: " + filename);
        BufferedImage image = ImageIO.read(imageUrl);
        // 파일은 있지만 이미지 디코딩에 실패한 경우도 오류로 처리한다.
        if (image == null) throw new IOException("PNG 파일을 읽을 수 없습니다: " + filename);
        return image;
    }

    // 운영체제의 팝업 트리거를 검사하여 우클릭 메뉴를 표시한다.
    private boolean maybeShowPopup(MouseEvent e) {
        if (!e.isPopupTrigger()) return false;
        JPopupMenu menu = new JPopupMenu();
        // 현재 이동 상태에 따라 메뉴 문구를 정하고 클릭 시 상태를 반전한다.
        JMenuItem walk = new JMenuItem(movementEnabled ? "자동 걷기 중지" : "자동 걷기 시작");
        walk.addActionListener(ev -> setMovementEnabled(!movementEnabled));
        // 제거 메뉴는 Manager에서 전달받은 콜백을 실행한다.
        JMenuItem remove = new JMenuItem("이 캐릭터 제거");
        remove.addActionListener(ev -> onRemove.run());
        menu.add(walk);
        menu.add(remove);
        // 마우스 이벤트의 패널 상대 좌표에 메뉴를 표시한다.
        menu.show(canvas, e.getX(), e.getY());
        return true;
    }

    // 8방향 중 하나를 무작위로 선택한다. 정지 방향은 제외한다.
    private void chooseRandomDirection() {
        int[][] directions = {{1,0},{1,1},{0,1},{-1,1},
                              {-1,0},{-1,-1},{0,-1},{1,-1}};
        int[] next = directions[random.nextInt(directions.length)];
        double length = Math.hypot(next[0], next[1]);
        velocityX = WALK_SPEED * next[0] / length;
        velocityY = WALK_SPEED * next[1] / length;
        // 35ms 타이머 기준 약 1~4초 동안 같은 방향으로 이동한다.
        stepsUntilTurn = 29 + random.nextInt(86);
        remainderX = remainderY = 0;
    }

    // 타이머 한 번마다 X와 Y를 함께 변경하고 화면 경계에서 반사한다.
    private void walkOneStep() {
        if (dragging || !movementEnabled || !isVisible()) return;
        if (stepsUntilTurn <= 0) chooseRandomDirection();
        stepsUntilTurn--;
        Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment()
            .getMaximumWindowBounds();
        int minX = screen.x, minY = screen.y;
        int maxX = minX + Math.max(0, screen.width - getWidth());
        int maxY = minY + Math.max(0, screen.height - getHeight());
        double x = getX() + velocityX + remainderX;
        double y = getY() + velocityY + remainderY;
        // 각 축의 경계를 독립적으로 검사하여 해당 축의 이동 방향을 반전한다.
        if (x < minX || x > maxX) {
            x = Math.max(minX, Math.min(x, maxX));
            velocityX = -velocityX;
        }
        if (y < minY || y > maxY) {
            y = Math.max(minY, Math.min(y, maxY));
            velocityY = -velocityY;
        }
        int nextX = (int) Math.round(x), nextY = (int) Math.round(y);
        remainderX = x - nextX;
        remainderY = y - nextY;
        if (velocityX != 0) facingLeft = velocityX < 0;
        setLocation(nextX, nextY);
        canvas.repaint();
    }

    // 드래그로 화면 밖에 나간 창을 사용 가능한 화면 범위로 보정한다.
    private void keepInsideScreen() {
        Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment()
            .getMaximumWindowBounds();
        int maxX = screen.x + Math.max(0, screen.width - getWidth());
        int maxY = screen.y + Math.max(0, screen.height - getHeight());
        // Math.min과 Math.max를 조합해 X와 Y를 각각 허용 범위로 제한한다.
        setLocation(Math.max(screen.x, Math.min(getX(), maxX)),
                    Math.max(screen.y, Math.min(getY(), maxY)));
    }

    // 보낸 사람과 메시지를 말풍선에 표시한다.
    public void showChatBubble(String sender, String message) {
        // EDT 외부에서 호출되면 EDT에 같은 작업을 예약하고 현재 호출을 종료한다.
        if (!SwingUtilities.isEventDispatchThread()) {
            SwingUtilities.invokeLater(() -> showChatBubble(sender, message));
            return;
        }
        // 보낸 사람 또는 메시지가 null이면 표시하지 않는다.
        if (sender == null || message == null) return;
        bubbleEmojiImage = null;
        // 닉네임 없이 메시지만 표시하며 실제 글꼴 폭으로 크기를 계산한다.
        layoutBubble(message, bubble.getContentPane().getFontMetrics(bubbleFont));
        bubble.getContentPane().repaint();
        updateBubblePosition();
        // 캐릭터가 보이는 경우에만 말풍선을 표시하고 4초 타이머를 다시 시작한다.
        if (isVisible()) {
            bubble.setVisible(true);
            bubbleHideTimer.restart();
        }
    }

    // 이모티콘 ID에 대응하는 이미지를 말풍선 중앙에 표시한다.
    public void showEmojiBubble(String emojiId) {
        if (!SwingUtilities.isEventDispatchThread()) {
            SwingUtilities.invokeLater(() -> showEmojiBubble(emojiId));
            return;
        }
        if (emojiId == null || emojiId.trim().isEmpty()) return;
        BufferedImage image = loadEmojiImage(emojiId);
        if (image == null) return;
        bubbleEmojiImage = image;
        bubbleLines = java.util.Collections.emptyList();
        layoutEmojiBubble(image);
        bubble.getContentPane().repaint();
        updateBubblePosition();
        if (isVisible()) {
            bubble.setVisible(true);
            bubbleHideTimer.restart();
        }
    }

    // 최대 크기의 안전한 중앙 영역에서 글자 단위로 줄바꿈한다.
    private BufferedImage loadEmojiImage(String emojiId) {
        try {
            URL emojiUrl = getClass().getResource(
                "/chiikawatalk/resources/emoticons/" + emojiId + ".png");
            return emojiUrl == null ? null : ImageIO.read(emojiUrl);
        } catch (IOException ex) {
            System.err.println("이모티콘 이미지 로딩 실패: " + emojiId);
            return null;
        }
    }

    private void layoutBubble(String message, FontMetrics fm) {
        int maxTextWidth = (int) (BUBBLE_WIDTH * 0.64);
        java.util.List<String> lines = new java.util.ArrayList<>();
        StringBuilder line = new StringBuilder();
        boolean truncated = false;
        for (int i = 0; i < message.length();) {
            int cp = message.codePointAt(i);
            i += Character.charCount(cp);
            if (cp == '\r') continue;
            String ch = new String(Character.toChars(cp));
            if (cp == '\n' || (line.length() > 0 && fm.stringWidth(line.toString() + ch) > maxTextWidth)) {
                lines.add(line.toString());
                line.setLength(0);
                if (lines.size() == MAX_BUBBLE_LINES) { truncated = true; break; }
                if (cp == '\n') continue;
            }
            line.append(ch);
        }
        if (lines.size() < MAX_BUBBLE_LINES) lines.add(line.toString());
        if (truncated) {
            int last = lines.size() - 1;
            String text = lines.get(last);
            while (!text.isEmpty() && fm.stringWidth(text + "...") > maxTextWidth) {
                text = text.substring(0, text.offsetByCodePoints(text.length(), -1));
            }
            lines.set(last, text + "...");
        }
        int widest = 0;
        for (String text : lines) widest = Math.max(widest, fm.stringWidth(text));
        // 이미지 비율을 유지하며 가로 폭과 줄 높이를 모두 고려한다.
        int widthForText = (int) Math.ceil((widest + 4) / 0.64);
        int widthForHeight = (int) Math.ceil((lines.size() * fm.getHeight() + 4)
                / 0.36 * BUBBLE_WIDTH / BUBBLE_HEIGHT);
        int width = Math.min(BUBBLE_WIDTH, Math.max(MIN_BUBBLE_WIDTH,
                Math.max(widthForText, widthForHeight)));
        int height = (int) Math.round(width * (double) BUBBLE_HEIGHT / BUBBLE_WIDTH);
        bubbleLines = lines;
        bubble.setSize(width, height);
    }

    // 이모티콘 말풍선은 안전 영역 안에 아이콘이 충분히 들어가도록 가로 크기를 계산한다.
    private void layoutEmojiBubble(BufferedImage image) {
        int widthForImage = (int) Math.ceil((image.getWidth() + 16) / 0.52);
        int heightForImage = (int) Math.ceil((image.getHeight() + 16) / 0.48
                * BUBBLE_WIDTH / (double) BUBBLE_HEIGHT);
        int width = Math.min(BUBBLE_WIDTH, Math.max(MIN_BUBBLE_WIDTH,
                Math.max(widthForImage, heightForImage)));
        int height = (int) Math.round(width * (double) BUBBLE_HEIGHT / BUBBLE_WIDTH);
        bubble.setSize(width, height);
    }

    // 말풍선을 캐릭터 오른쪽 위에 배치하고 화면 경계를 보정한다.
    private void updateBubblePosition() {
        Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment()
            .getMaximumWindowBounds();
        // 캐릭터 중앙보다 25px 오른쪽에서 말풍선이 시작되도록 배치한다.
        int desiredX = getX() + getWidth() / 2 + 25;
        // 말풍선 하단이 캐릭터 머리보다 25px 아래에 오도록 배치한다.
        int desiredY = getY() - bubble.getHeight() + 25;
        // 화면 밖으로 나가지 않도록 좌표를 제한한다.
        int x = Math.max(screen.x, Math.min(desiredX,
            screen.x + screen.width - bubble.getWidth()));
        int y = Math.max(screen.y, Math.min(desiredY,
            screen.y + screen.height - bubble.getHeight()));
        bubble.setLocation(x, y);
    }

    // 음성 파일 재생 실패 시 콘솔에 오류 출력 (시스템 알림음 대체 없음)
    // 캐릭터별 WAV를 처음 재생할 때만 로딩하고 이후 Clip을 재사용한다.
    public void playNotification() {
        try {
            // 아직 음성 Clip이 준비되지 않은 경우에만 파일을 읽는다.
            if (notificationClip == null) {

                // 클래스패스 기준 음성 리소스 경로를 구성한다.
                String path =
                    "/chiikawatalk/resources/sounds/"
                    + soundFilename;

                // 실제 리소스 URL을 검색한다.
                URL url = getClass().getResource(path);

                // 경로 및 검색 결과를 콘솔에 출력하여 파일 문제를 진단한다.
                System.out.println("[음성 경로] " + path);
                System.out.println("[검색 결과] " + url);

                // 파일이 없으면 오류를 출력하고 재생을 중단한다.
                if (url == null) {
                    System.err.println("[오류] 음성 파일 없음");
                    return;
                }

                // AudioInputStream을 열고 try-with-resources로 자동 해제한다.
                try (javax.sound.sampled.AudioInputStream audio =
                        javax.sound.sampled.AudioSystem
                            .getAudioInputStream(url)) {

                    // 샘플링 주파수 및 인코딩 등 실제 오디오 형식을 출력한다.
                    System.out.println(
                        "[오디오 형식] " + audio.getFormat()
                    );

                    // Java Sound에서 재생 가능한 Clip을 얻는다.
                    javax.sound.sampled.Clip clip =
                        javax.sound.sampled.AudioSystem.getClip();

                    try {
                        // 음성 데이터를 Clip에 로딩한 후 필드에 저장한다.
                        clip.open(audio);
                        notificationClip = clip;
                    // 로딩 실패 시 생성한 Clip을 닫고 예외를 바깥 catch로 전달한다.
                    } catch (Exception ex) {
                        clip.close();
                        throw ex;
                    }
                }
            }

            // 재생 중인 음성을 중단하고 처음부터 다시 재생한다.
            notificationClip.stop();
            notificationClip.setFramePosition(0);
            notificationClip.start();

            System.out.println("[알림음 재생 성공] " + soundFilename);

        // 지원하지 않는 형식 등 오류가 발생하면 콘솔에 상세 예외를 출력한다.
        } catch (Exception ex) {
            System.err.println("[알림음 재생 실패]");
            ex.printStackTrace();
        }
    }

    // 말풍선 타이머를 중지하고 말풍선을 즉시 숨긴다.
    public void hideBubble() {
        bubbleHideTimer.stop();
        bubble.setVisible(false);
    }

    // JWindow의 표시 메서드를 재정의해 캐릭터 숨김 시 부가 기능도 중단한다.
    @Override
    public void setVisible(boolean visible) {
        // 부모 클래스의 실제 창 표시 기능을 호출한다.
        super.setVisible(visible);
        // 숨김 상태에서는 말풍선도 숨기고 재생 중인 음성도 중지한다.
        if (!visible && bubble != null) bubble.setVisible(false);
        if (!visible && notificationClip != null) notificationClip.stop();
    }

    // 자동 이동 상태를 변경한다. 타이머는 이 값을 검사한다.
    public void setMovementEnabled(boolean enabled) {
        movementEnabled = enabled;
    }

    // 캐릭터 제거 시 오디오, 타이머 및 창 자원을 모두 해제한다.
    public void closePet() {
        // Clip을 닫고 참조를 비워 오디오 자원을 반환한다.
        if (notificationClip != null) { notificationClip.close(); notificationClip = null; }
        // 이동, 애니메이션, 말풍선 타이머를 모두 중지한다.
        walkTimer.stop();
        animationTimer.stop();
        bubbleHideTimer.stop();
        // 말풍선 창과 캐릭터 창을 폐기한다.
        bubble.dispose();
        dispose();
    }

    // 이미지와 닉네임을 직접 렌더링하는 내부 패널 클래스.
    private class PetCanvas extends JPanel {
        private static final long serialVersionUID = 1L;
        // 패널을 불투명하게 칠하지 않아 창의 투명 배경을 유지한다.
        PetCanvas() { setOpaque(false); }

        @Override
        // Swing이 패널을 다시 그릴 때 호출하는 메서드.
        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            // 원본 Graphics에 영향을 주지 않도록 복사본을 생성한다.
            Graphics2D g = (Graphics2D) graphics.create();
            try {
                // 이미지 크기 조절과 글자/도형 렌더링 품질을 높이는 옵션을 설정한다.
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                                   RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                                   RenderingHints.VALUE_ANTIALIAS_ON);
                // 현재 프레임 인덱스에 해당하는 이미지를 선택한다.
                BufferedImage currentImage = walkFrames[frameIndex];
                // 왼쪽 이동은 원본 방향, 오른쪽 이동은 가로 반전으로 그린다.
                if (facingLeft) {
                    g.drawImage(currentImage, 3, 0, IMAGE_SIZE, IMAGE_SIZE, null);
                } else {
                    // 오른쪽으로 이동할 때 좌우 반전 (원본 이미지는 변경하지 않음).
                    g.drawImage(currentImage, 3 + IMAGE_SIZE, 0, -IMAGE_SIZE, IMAGE_SIZE, null);
                }
                // 닉네임 글꼴을 설정하고 문자열 폭을 측정한다.
                g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
                int textWidth = g.getFontMetrics().stringWidth(nickname);
                // 닉네임이 패널 중앙에 오도록 X 좌표를 계산한다.
                int x = Math.max(1, (getWidth() - textWidth) / 2);
                // 밝은 글자를 한 픽셀 어긋나게 먼저 그려 가독성을 높인다.
                g.setColor(new Color(255, 255, 255, 235));
                g.drawString(nickname, x + 1, 141);
                // 어두운 색의 실제 닉네임을 그린다.
                g.setColor(new Color(40, 37, 38));
                g.drawString(nickname, x, 140);
            // 예외 발생 여부와 관계없이 복사한 Graphics 자원을 해제한다.
            } finally {
                g.dispose();
            }
        }
    }
}
