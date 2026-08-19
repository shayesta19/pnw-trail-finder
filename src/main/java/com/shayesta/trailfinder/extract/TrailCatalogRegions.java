package com.shayesta.trailfinder.extract;

import java.util.List;

/**
 * The region names the extractor is allowed to recognise.
 * <p>
 * Narrow on purpose: extraction should not invent a region the catalog has never heard of, and the
 * extractor has no other reason to depend on the catalog.
 */
public interface TrailCatalogRegions {

    List<String> regionNames();
}
