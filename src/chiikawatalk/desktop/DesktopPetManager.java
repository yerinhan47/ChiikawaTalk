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
    private final Map<String, DesktopPetWindow> pets = new LinkedHashMap<>();
    private final Map<String, Boolean> petEnabled = new LinkedHashMap<>();
    private volatile boolean soundEnabled = true;
    // 전체 버튼의 마지막 상태 및 신규 캐릭터의 기본값
    private boolean visible = true;
    private volatile boolean movementEnabled = true;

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
                DesktopPetWindow window = new DesktopPetWindow(
                    nickname,
                    characterId,
                    pets.size(),
                    () -> removePet(nickname)
                );

                pets.put(nickname, window);

                window.setMovementEnabled(movementEnabled);
                window.setVisible(petEnabled.computeIfAbsent(nickname, name -> visible));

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

    public void ensurePet(String nickname, String characterId) {
        onEdt(() -> {
            if (!pets.containsKey(nickname)) addPet(nickname, characterId);
        });
    }

    public void showMessage(String nickname, String message) {
        onEdt(() -> {
            DesktopPetWindow pet = pets.get(nickname);
            if (pet != null && pet.isVisible()) {
                pet.showChatBubble(nickname, message);
                if (soundEnabled) pet.playNotification();
            }
        });
    }

    public void hideBubbles() {
        onEdt(() -> {
            for (DesktopPetWindow pet : pets.values()) pet.hideBubble();
        });
    }

    public void removePet(String nickname) {
        onEdt(() -> removePetInternal(nickname));
    }

    private void removePetInternal(String nickname) {
        DesktopPetWindow existing = pets.remove(nickname);
        if (existing != null) existing.closePet();
        petEnabled.remove(nickname);
    }

    public void clear() {
        onEdt(() -> {
            clearForRefresh();
            petEnabled.clear();
        });
    }

    // 참여자 목록 갱신 시 개별 숨김 설정 유지
    public void clearForRefresh() {
        onEdt(() -> {
            for (DesktopPetWindow pet : pets.values()) pet.closePet();
            pets.clear();
        });
    }

    public void setPetsVisible(boolean enabled) {
        onEdt(() -> {
            visible = enabled;
            petEnabled.replaceAll((name, old) -> enabled);
            pets.forEach((name, pet) -> {
                petEnabled.put(name, enabled);
                pet.setVisible(enabled);
            });
        });
    }

    // 아래 설정 조회 및 메뉴 호출은 EDT에서 수행한다.
    public boolean isPetEnabled(String nickname) {
        return petEnabled.getOrDefault(nickname, visible);
    }

    public void setPetEnabled(String nickname, boolean enabled) {
        onEdt(() -> {
            petEnabled.put(nickname, enabled);
            DesktopPetWindow pet = pets.get(nickname);
            if (pet != null) pet.setVisible(enabled);
        });
    }

    public boolean isSoundEnabled() { return soundEnabled; }
    public void setSoundEnabled(boolean enabled) { soundEnabled = enabled; }

    public boolean isPetsVisible() { return visible; }

    public void setMovementEnabled(boolean enabled) {
        movementEnabled = enabled;
        onEdt(() -> {
            for (DesktopPetWindow pet : pets.values()) pet.setMovementEnabled(enabled);
        });
    }

    public boolean isMovementEnabled() { return movementEnabled; }

    private static void onEdt(Runnable task) {
        if (SwingUtilities.isEventDispatchThread()) task.run();
        else SwingUtilities.invokeLater(task);
    }
}
