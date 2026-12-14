package chiikawatalk.desktop;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;

/**
 * 닉네임별 데스크톱 캐릭터 창 관리. 이후 ChiikawaTalk의 MEMBER/LEFT와 연동 가능.
 */
public class DesktopPetManager {
    // 닉네임을 키로 캐릭터 창을 저장한다. LinkedHashMap은 삽입 순서를 유지한다.
    private final Map<String, DesktopPetWindow> pets = new LinkedHashMap<>();
    // 닉네임별 ON/OFF 상태를 저장한다. 개별 버튼과 전체 버튼이 동일한 맵을 변경한다.
    private final Map<String, Boolean> petEnabled = new LinkedHashMap<>();
    // 알림음 사용 여부. volatile은 다른 스레드에서 변경한 값의 가시성을 보장한다.
    private volatile boolean soundEnabled = true;
    // 전체 버튼의 마지막 상태 및 신규 캐릭터의 기본값
    private boolean visible = true;
    // 새 캐릭터에도 적용할 자동 이동 기본 상태.
    private volatile boolean movementEnabled = true;

    // 닉네임과 캐릭터 ID를 받아 EDT에서 캐릭터 창을 생성한다.
    public void addPet(String nickname, String characterId) {
        onEdt(() -> {

            // 닉네임이 유효하지 않으면 생성하지 않는다.
            if (nickname == null || nickname.trim().isEmpty()) {
                return;
            }

            // 이미 생성된 캐릭터가 있다면 중복 생성하지 않는다.
            if (pets.containsKey(nickname)) {
                return;
            }

            try {
                // 현재 캐릭터 수를 배치 슬롯으로 전달하고 제거 콜백을 연결한다.
                DesktopPetWindow window = new DesktopPetWindow(
                    nickname,
                    characterId,
                    pets.size(),
                    () -> removePet(nickname)
                );

                // 생성된 창을 닉네임으로 등록하여 이후 채팅 및 상태 변경에 사용한다.
                pets.put(nickname, window);

                // 자동 이동 상태를 적용하고, 기존 개별 설정이 없으면 전체 버튼의 마지막 상태를 사용한다.
                window.setMovementEnabled(movementEnabled);
                window.setVisible(petEnabled.computeIfAbsent(nickname, name -> visible));

            // 이미지 로딩 실패 또는 잘못된 캐릭터 ID를 사용자에게 알린다.
            } catch (IOException | IllegalArgumentException ex) {
                JOptionPane.showMessageDialog(
                    null,
                    ex.getMessage(),
                    "캐릭터 표시 오류",
                    JOptionPane.ERROR_MESSAGE
                );
            }
        });
    }

    // 해당 닉네임의 창이 없을 때만 생성한다.
    public void ensurePet(String nickname, String characterId) {
        onEdt(() -> {
            if (!pets.containsKey(nickname)) addPet(nickname, characterId);
        });
    }

    // 채팅을 보낸 닉네임의 캐릭터를 찾아 말풍선과 알림음을 처리한다.
    public void showMessage(String nickname, String message) {
        onEdt(() -> {
            DesktopPetWindow pet = pets.get(nickname);
            // 숨겨진 캐릭터에는 말풍선과 알림음을 실행하지 않는다.
            if (pet != null && pet.isVisible()) {
                pet.showChatBubble(nickname, message);
                if (soundEnabled) pet.playNotification();
            }
        });
    }

    // 채팅 이모티콘을 말풍선 이미지로 표시한다.
    public void showEmoji(String nickname, String emojiId) {
        onEdt(() -> {
            DesktopPetWindow pet = pets.get(nickname);
            if (pet != null && pet.isVisible()) {
                pet.showEmojiBubble(emojiId);
                if (soundEnabled) pet.playNotification();
            }
        });
    }

    // 모든 캐릭터의 말풍선만 숨긴다.
    public void hideBubbles() {
        onEdt(() -> {
            for (DesktopPetWindow pet : pets.values()) pet.hideBubble();
        });
    }

    // 캐릭터 제거 작업을 EDT에서 수행한다.
    public void removePet(String nickname) {
        onEdt(() -> removePetInternal(nickname));
    }

    // 맵에서 창을 제거하고 타이머 및 창 자원을 정리한 뒤 개별 상태도 삭제한다.
    private void removePetInternal(String nickname) {
        DesktopPetWindow existing = pets.remove(nickname);
        if (existing != null) existing.closePet();
        petEnabled.remove(nickname);
    }

    // 전체 창과 개별 표시 설정을 초기화한다. 전체 버튼의 마지막 상태는 유지된다.
    public void clear() {
        onEdt(() -> {
            clearForRefresh();
            petEnabled.clear();
        });
    }

    // 참여자 목록 갱신 시 개별 숨김 설정 유지
    public void clearForRefresh() {
        onEdt(() -> {
            // 기존 창의 자원을 해제하되 petEnabled 맵은 유지한다.
            for (DesktopPetWindow pet : pets.values()) pet.closePet();
            pets.clear();
        });
    }

    // 전체 버튼이 지정한 값을 모든 개별 상태에 일괄 적용한다.
    public void setPetsVisible(boolean enabled) {
        onEdt(() -> {
            // 다음 전체 버튼 클릭 방향과 신규 캐릭터 기본값을 저장한다.
            visible = enabled;
            // 기존 개별 상태를 모두 같은 값으로 덮어쓴다.
            petEnabled.replaceAll((name, old) -> enabled);
            // 현재 생성된 창의 상태와 실제 표시 여부를 함께 변경한다.
            pets.forEach((name, pet) -> {
                petEnabled.put(name, enabled);
                pet.setVisible(enabled);
            });
        });
    }

    // 아래 설정 조회 및 메뉴 호출은 EDT에서 수행한다.
    // 개별 상태가 없으면 전체 버튼의 마지막 값을 기본값으로 반환한다.
    public boolean isPetEnabled(String nickname) {
        return petEnabled.getOrDefault(nickname, visible);
    }

    // 선택된 닉네임의 상태만 변경한다. 전체 버튼 상태와 독립적으로 표시할 수 있다.
    public void setPetEnabled(String nickname, boolean enabled) {
        onEdt(() -> {
            petEnabled.put(nickname, enabled);
            DesktopPetWindow pet = pets.get(nickname);
            if (pet != null) pet.setVisible(enabled);
        });
    }

    // 알림음 설정 조회. 설정 변경은 이후 메시지의 재생 여부에 반영된다.
    public boolean isSoundEnabled() { return soundEnabled; }
    public void setSoundEnabled(boolean enabled) { soundEnabled = enabled; }

    // 모든 창의 실제 표시 여부가 아니라 전체 버튼의 마지막 상태를 반환한다.
    public boolean isPetsVisible() { return visible; }

    // 자동 이동 기본값을 변경하고 현재 모든 창에도 적용한다.
    public void setMovementEnabled(boolean enabled) {
        movementEnabled = enabled;
        onEdt(() -> {
            for (DesktopPetWindow pet : pets.values()) pet.setMovementEnabled(enabled);
        });
    }

    // 자동 이동 기본 상태를 반환한다.
    public boolean isMovementEnabled() { return movementEnabled; }

    // Swing UI 작업을 EDT로 전달하는 공통 메서드.
    private static void onEdt(Runnable task) {
        // 이미 EDT라면 즉시 실행하고, 아니면 이벤트 큐에 등록한다.
        if (SwingUtilities.isEventDispatchThread()) task.run();
        else SwingUtilities.invokeLater(task);
    }
}
