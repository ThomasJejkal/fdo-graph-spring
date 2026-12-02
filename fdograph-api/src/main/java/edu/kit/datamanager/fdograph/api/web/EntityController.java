package edu.kit.datamanager.fdograph.api.web;

import java.util.List;

import edu.kit.datamanager.fdograph.core.model.Entities;
import edu.kit.datamanager.fdograph.core.model.Results.Entity;
import edu.kit.datamanager.fdograph.core.model.Results.EntityDetail;
import edu.kit.datamanager.fdograph.core.model.Results.Page;
import edu.kit.datamanager.fdograph.core.query.EntityService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** People (ORCiD) and organizations (ROR) that appear as values, and the FDOs they have. */
@RestController
@RequestMapping("/entities")
public class EntityController {

    private final EntityService entities;

    public EntityController(EntityService entities) {
        this.entities = entities;
    }

    /**
     * Search people and organizations by name, or look one up by its ORCiD or ROR identifier. {@code q} is a Lucene
     * query as in the other searches; {@code kind} is {@code person} or {@code organization}.
     */
    @GetMapping
    public List<Entity> search(
            @RequestParam String q,
            @RequestParam(required = false) String kind,
            @RequestParam(defaultValue = Limits.DEFAULT_SKIP) long skip,
            @RequestParam(defaultValue = Limits.DEFAULT_LIMIT) long limit) {
        if (kind != null && !kind.equals(Entities.PERSON) && !kind.equals(Entities.ORGANIZATION)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "kind must be person or organization");
        }
        return entities.search(Limits.text(q), kind, Limits.checkSkip(skip), Limits.checkLimit(limit));
    }

    /**
     * One person or organization: its names, the info types it appears under, the organizations it is affiliated with
     * or part of, and for an organization the people and organizations below it. Its FDO count is that of everything
     * below it, too.
     */
    @GetMapping("/detail")
    public EntityDetail detail(@RequestParam String id) {
        return entities.inspect(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "unknown entity " + id));
    }

    /**
     * The PIDs of the FDOs of a person or organization. For an organization, those of its people count and of the
     * organizations below it. {@code infoType} restricts to one role, e.g., contact.
     */
    @GetMapping("/fdos")
    public Page<String> fdos(
            @RequestParam String id,
            @RequestParam(required = false) String infoType,
            @RequestParam(defaultValue = Limits.DEFAULT_SKIP) long skip,
            @RequestParam(defaultValue = Limits.DEFAULT_LIMIT) long limit) {
        return entities.fdos(id, infoType, Limits.checkSkip(skip), Limits.checkLimit(limit));
    }
}
