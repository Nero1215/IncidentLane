package dev.nero.incidentlane;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@SpringBootApplication
public class IncidentLane {
    public static void main(String[] args) { SpringApplication.run(IncidentLane.class, args); }
}

@RestController
@RequestMapping("/incidents")
class IncidentController {
    private final JdbcTemplate db;

    IncidentController(JdbcTemplate db) { this.db = db; }

    record Create(String title) {}
    record Transition(Integer revision, String note) {}
    record Incident(UUID id, String title, String phase, int revision) {}

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public Incident create(@RequestBody Create body) {
        String title = required(body.title(), 100);
        UUID id = UUID.randomUUID();
        db.update("INSERT INTO incident VALUES (?, ?, 'OPEN', 0)", id, title);
        db.update("INSERT INTO incident_event(incident_id,revision,phase,note) VALUES (?,0,'OPEN',?)", id, title);
        return new Incident(id, title, "OPEN", 0);
    }

    @GetMapping("/{id}")
    public Incident get(@PathVariable UUID id) {
        return db.query("SELECT * FROM incident WHERE id=?", (r,n) ->
            new Incident(r.getObject("id", UUID.class), r.getString("title"), r.getString("phase"), r.getInt("revision")), id)
            .stream().findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @GetMapping("/{id}/events")
    public List<Map<String,Object>> events(@PathVariable UUID id) {
        get(id);
        return db.queryForList("SELECT revision,phase,note,changed_at FROM incident_event WHERE incident_id=? ORDER BY revision", id);
    }

    @PostMapping("/{id}/acknowledge")
    @Transactional
    public Incident acknowledge(@PathVariable UUID id, @RequestBody Transition body) {
        return move(id, body, "OPEN", "ACKNOWLEDGED");
    }

    @PostMapping("/{id}/resolve")
    @Transactional
    public Incident resolve(@PathVariable UUID id, @RequestBody Transition body) {
        return move(id, body, "ACKNOWLEDGED", "RESOLVED");
    }

    private Incident move(UUID id, Transition body, String from, String to) {
        if (body.revision() == null || body.revision() < 0)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Nonnegative revision required");
        String note = required(body.note(), 300);
        Incident old = get(id);
        int changed = db.update("UPDATE incident SET phase=?,revision=revision+1 WHERE id=? AND phase=? AND revision=?",
            to, id, from, body.revision());
        if (changed != 1) throw new ResponseStatusException(HttpStatus.CONFLICT, "Wrong phase or stale revision");
        int revision = body.revision() + 1;
        db.update("INSERT INTO incident_event(incident_id,revision,phase,note) VALUES (?,?,?,?)", id, revision, to, note);
        return new Incident(id, old.title(), to, revision);
    }

    private static String required(String raw, int max) {
        if (raw == null || raw.isBlank() || raw.strip().length() > max)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Missing or too long text");
        return raw.strip();
    }
}
