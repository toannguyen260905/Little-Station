package vn.qnu.littlestation;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class StationApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper mapper;

    @Test
    void servesDashboardStateHistoryCsvAlertsAndBackup() throws Exception {
        mockMvc.perform(get("/index.html"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML));

        mockMvc.perform(get("/api/state"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lcd.length()").value(2))
                .andExpect(jsonPath("$.sensor.ok").value(true))
                .andExpect(jsonPath("$.weather.valid").value(true))
                .andExpect(jsonPath("$.config.schema").value(1));

        mockMvc.perform(get("/api/history").param("minutes", "360"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.capacity").value(1440))
                .andExpect(jsonPath("$.points").isArray());

        mockMvc.perform(get("/api/history.csv"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", "attachment; filename=tram-nho-history.csv"))
                .andExpect(content().string(org.hamcrest.Matchers.startsWith("timestamp_vietnam,uptime_seconds")));

        mockMvc.perform(get("/api/alerts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.events").isArray());

        mockMvc.perform(get("/api/backup"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", "attachment; filename=tram-nho-config.json"));
    }

    @Test
    void enforcesOptimisticRevisionCheckOnConfigUpdate() throws Exception {
        MvcResult getRes = mockMvc.perform(get("/api/config"))
                .andExpect(status().isOk())
                .andReturn();
        ObjectNode cfg = (ObjectNode) mapper.readTree(getRes.getResponse().getContentAsString());
        long originalRev = cfg.get("revision").asLong();
        cfg.put("name", "QNU IoT Lab Station");

        MvcResult postRes = mockMvc.perform(post("/api/config")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(cfg)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ok").value(true))
                .andExpect(jsonPath("$.config.name").value("QNU IoT Lab Station"))
                .andExpect(jsonPath("$.config.revision").value(originalRev + 1))
                .andReturn();

        JsonNode updated = mapper.readTree(postRes.getResponse().getContentAsString());
        assertThat(updated.path("config").path("revision").asLong()).isEqualTo(originalRev + 1);

        // Stale revision must fail with HTTP 409 Conflict
        mockMvc.perform(post("/api/config")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(cfg)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").exists());
    }

    @Test
    void handlesActionsFireTestWifiScanAndHardwareTelemetryIngest() throws Exception {
        mockMvc.perform(post("/api/action")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"next\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ok").value(true));

        mockMvc.perform(post("/api/action")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"test-fire\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/fire"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.source").value("test"))
                .andExpect(jsonPath("$.remainingMs").value(org.hamcrest.Matchers.greaterThan(0)));

        mockMvc.perform(post("/api/wifi/scan"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.scanning").value(true));

        mockMvc.perform(post("/api/telemetry")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"temperature\":31.5,\"humidity\":62.0,\"ssid\":\"QNU-Lab\",\"ip\":\"192.168.7.22\",\"rssi\":-51}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ok").value(true));

        mockMvc.perform(get("/api/state"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sensor.temperature").value(31.5))
                .andExpect(jsonPath("$.network.ssid").value("QNU-Lab"));
    }
}
