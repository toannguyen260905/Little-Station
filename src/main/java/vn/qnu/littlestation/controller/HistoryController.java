package vn.qnu.littlestation.controller;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.qnu.littlestation.service.HistoryService;

import java.util.Map;

@RestController
@RequestMapping("/api")
public class HistoryController {

    private final HistoryService historyService;

    public HistoryController(HistoryService historyService) {
        this.historyService = historyService;
    }

    @GetMapping("/history")
    public ResponseEntity<Map<String, Object>> getHistory(
            @RequestParam(name = "minutes", defaultValue = "360") int minutes
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(historyService.buildHistoryResponse(minutes));
    }

    @GetMapping(value = "/history.csv", produces = "text/csv; charset=utf-8")
    public ResponseEntity<String> exportCsv() {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=tram-nho-history.csv")
                .contentType(MediaType.parseMediaType("text/csv; charset=utf-8"))
                .body(historyService.exportCsv());
    }
}
