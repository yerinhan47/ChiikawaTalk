package chiikawatalk.desktop;

import java.awt.AWTException;
import java.awt.Image;
import java.awt.MenuItem;
import java.awt.PopupMenu;
import java.awt.SystemTray;
import java.awt.TrayIcon;
import java.net.URL;
import javax.swing.ImageIcon;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;

/** Java 21 / Eclipse: Run As > Java Application */
// 독립 실행용 진입 클래스. 채팅 서버 없이 캐릭터와 트레이 메뉴를 테스트한다.
public final class DesktopPetMain {
    // 외부에서 이 클래스의 인스턴스를 생성하지 못하도록 제한한다.
    private DesktopPetMain() { }

    // Java 프로그램의 시작점.
    public static void main(String[] args) {
        // Swing UI 생성과 변경을 이벤트 디스패치 스레드(EDT)에서 실행한다.
        SwingUtilities.invokeLater(() -> {
            // 닉네임별 캐릭터 창과 상태를 관리하는 객체를 생성한다.
            DesktopPetManager manager = new DesktopPetManager();
            // 기본 캐릭터를 한 개 생성한다.
            manager.addPet("치이카와", "CHIIKAWA");
            installTray(manager);
        });
    }

    // Windows 시스템 트레이에 제어 메뉴를 등록한다.
    private static void installTray(DesktopPetManager manager) {
        // 현재 운영체제에서 시스템 트레이를 지원하는지 검사한다.
        if (!SystemTray.isSupported()) {
            System.out.println("시스템 트레이를 사용할 수 없습니다. 캐릭터를 우클릭해 제거하세요.");
            return;
        }
        // 클래스패스에서 트레이 아이콘으로 사용할 PNG를 검색한다.
        URL imageUrl = DesktopPetMain.class.getResource(
            "/chiikawatalk/resources/characters/chiikawa.png");
        // 이미지가 없으면 트레이 등록을 중단한다.
        if (imageUrl == null) return;
        Image iconImage = new ImageIcon(imageUrl).getImage();
        // 트레이 아이콘을 우클릭했을 때 표시할 메뉴를 만든다.
        PopupMenu menu = new PopupMenu();
        MenuItem visibility = new MenuItem("캐릭터 숨기기");
        // 전체 표시 상태를 반전하고 메뉴 문구를 다음 동작에 맞게 변경한다.
        visibility.addActionListener(e -> {
            boolean next = !manager.isPetsVisible();
            manager.setPetsVisible(next);
            visibility.setLabel(next ? "캐릭터 숨기기" : "캐릭터 보이기");
        });
        // 자동 이동을 제어하는 메뉴 항목을 생성한다.
        MenuItem movement = new MenuItem("자동 걷기 중지");
        // 현재 자동 이동 상태의 반대 값을 모든 캐릭터에 적용한다.
        movement.addActionListener(e -> {
            boolean next = !manager.isMovementEnabled();
            manager.setMovementEnabled(next);
            movement.setLabel(next ? "자동 걷기 중지" : "자동 걷기 시작");
        });
        // 캐릭터별 추가 메뉴를 등록한다. 같은 닉네임은 Manager에서 중복 방지한다.
        MenuItem addHachiware = new MenuItem("하치와레 추가");
        addHachiware.addActionListener(e -> manager.addPet("하치와레", "HACHIWARE"));
        MenuItem addUsagi = new MenuItem("우사기 추가");
        addUsagi.addActionListener(e -> manager.addPet("우사기", "USAGI"));
        MenuItem exit = new MenuItem("프로그램 종료");
        // 메뉴 항목을 순서대로 배치하고 구분선을 삽입한다.
        menu.add(visibility);
        menu.add(movement);
        menu.addSeparator();
        menu.add(addHachiware);
        menu.add(addUsagi);
        menu.addSeparator();
        menu.add(exit);
        // 아이콘 이미지, 설명 문구, 팝업 메뉴를 하나의 트레이 아이콘으로 구성한다.
        TrayIcon trayIcon = new TrayIcon(iconImage, "DesktopChiikawa", menu);
        trayIcon.setImageAutoSize(true);
        // 종료 시 캐릭터 자원과 트레이 아이콘을 제거한 뒤 JVM을 종료한다.
        exit.addActionListener(e -> {
            manager.clear();
            SystemTray.getSystemTray().remove(trayIcon);
            System.exit(0);
        });
        // 시스템 트레이 등록을 시도하고 실패하면 오류 대화상자를 표시한다.
        try {
            SystemTray.getSystemTray().add(trayIcon);
        } catch (AWTException ex) {
            JOptionPane.showMessageDialog(null,
                "트레이 등록 실패: " + ex.getMessage());
        }
    }
}
