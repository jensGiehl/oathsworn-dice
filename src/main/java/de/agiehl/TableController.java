package de.agiehl;

import java.util.Map;

import jakarta.servlet.http.HttpSession;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;

@Controller
class TableController {
    private final GameTables tables;

    TableController(GameTables tables) {
        this.tables = tables;
    }

    @GetMapping("/spiel/{code:[0-9]{4}}")
    String room() {
        return "forward:/index.html";
    }

    @PostMapping(value = "/api/spiele", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    Map<String, String> create(HttpSession session) {
        return Map.of("code", tables.create(session.getId()));
    }

    @PostMapping(value = "/api/spiele/{code}/beitritt", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    Map<String, String> join(@PathVariable String code, @RequestBody Join request, HttpSession session) {
        tables.get(code).join(session.getId(), request.name);
        return Map.of("code", code);
    }

    @GetMapping("/api/spiele/{code}")
    ResponseEntity<?> state(@PathVariable String code, @RequestParam(defaultValue = "-1") int after,
                            HttpSession session) throws InterruptedException {
        Game game = tables.get(code);
        if (!game.isMember(session.getId())) {
            return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Map.of("join", true));
        }
        var state = game.state(session.getId(), after, after >= 0);
        return state == null ? ResponseEntity.noContent().build()
                : ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(state);
    }

    @PostMapping(value = "/api/spiele/{code}/aktionen", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    Game.View act(@PathVariable String code, @RequestBody Game.Command command, HttpSession session) {
        return tables.get(code).act(session.getId(), command);
    }

    @ExceptionHandler(GameRule.class)
    ResponseEntity<?> rule(GameRule error) {
        return ResponseEntity.status(error.status).body(Map.of("message", error.getMessage()));
    }

    record Join(String name) {}
}
