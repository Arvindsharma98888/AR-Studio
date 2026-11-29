package com.arstudio.backend.db;

/**
 * Entity representing an entry in the object_catalog relational table.
 */
public class CatalogObjectEntity {
    private final long id;
    private final String objectName;
    private final String objectType;
    private final String description;
    private final String defaultColor;
    private final int triangles;
    private final boolean compound;
    private final float boundingVolumeM3;

    public CatalogObjectEntity(long id, String objectName, String objectType, String description,
                               String defaultColor, int triangles, boolean compound, float boundingVolumeM3) {
        this.id = id;
        this.objectName = objectName;
        this.objectType = objectType;
        this.description = description;
        this.defaultColor = defaultColor;
        this.triangles = triangles;
        this.compound = compound;
        this.boundingVolumeM3 = boundingVolumeM3;
    }

    public long getId() { return id; }
    public String getObjectName() { return objectName; }
    public String getObjectType() { return objectType; }
    public String getDescription() { return description; }
    public String getDefaultColor() { return defaultColor; }
    public int getTriangles() { return triangles; }
    public boolean isCompound() { return compound; }
    public float getBoundingVolumeM3() { return boundingVolumeM3; }
}
