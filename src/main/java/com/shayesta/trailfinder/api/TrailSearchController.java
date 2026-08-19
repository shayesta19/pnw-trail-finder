package com.shayesta.trailfinder.api;

import com.shayesta.trailfinder.catalog.TrailCatalog;
import com.shayesta.trailfinder.domain.Trail;
import com.shayesta.trailfinder.search.SearchResult;
import com.shayesta.trailfinder.search.TrailSearchService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api")
public class TrailSearchController {

    private final TrailSearchService search;
    private final TrailCatalog catalog;

    public TrailSearchController(TrailSearchService search, TrailCatalog catalog) {
        this.search = search;
        this.catalog = catalog;
    }

    @PostMapping("/search")
    public SearchResult search(@Valid @RequestBody SearchRequest request) {
        return search.search(request.query(), request.asOf(), request.limitOrDefault());
    }

    /** The catalog as loaded, so a caller can see the universe a search was drawn from. */
    @GetMapping("/trails")
    public List<Trail> trails() {
        return catalog.all();
    }
}
