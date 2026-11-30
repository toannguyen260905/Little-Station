package vn.qnu.littlestation;

import org.junit.jupiter.api.Test;
import vn.qnu.littlestation.model.LunarDate;
import vn.qnu.littlestation.service.LunarCalendarService;

import static org.assertj.core.api.Assertions.assertThat;

class LunarCalendarServiceTest {

    private final LunarCalendarService service = new LunarCalendarService();

    @Test
    void convertsKnownVietnameseLunarDatesAccurately() {
        // 2025 Tet (Lunar New Year): Jan 29, 2025 = 01/01/2025 Lunar
        LunarDate tet2025 = service.convertSolarToLunar(29, 1, 2025, 7.0);
        assertThat(tet2025).isEqualTo(new LunarDate(1, 1, 2025, false));

        // 2026 Tet (Lunar New Year): Feb 17, 2026 = 01/01/2026 Lunar
        LunarDate tet2026 = service.convertSolarToLunar(17, 2, 2026, 7.0);
        assertThat(tet2026).isEqualTo(new LunarDate(1, 1, 2026, false));
    }
}
