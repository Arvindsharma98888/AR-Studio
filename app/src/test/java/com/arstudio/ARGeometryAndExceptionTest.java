package com.arstudio;

import com.arstudio.ar.ObjectRenderableFactory;
import com.arstudio.db.PlacedObjectRecord;
import com.arstudio.db.SceneRecord;
import com.arstudio.exception.ARCustomException;
import com.arstudio.exception.DatabaseOperationException;
import com.arstudio.exception.SurfaceNotDetectedException;
import com.arstudio.model.ArObjectType;
import com.arstudio.model.geometry.ARGeometry;
import com.arstudio.model.geometry.CompoundGeometry;
import com.arstudio.model.geometry.PrimitiveGeometry;
import org.junit.Test;

import static org.junit.Assert.*;

/**
 * Unit tests verifying OOP polymorphism, custom exceptions, and DB record contracts.
 */
public class ARGeometryAndExceptionTest {

    @Test
    public void testPrimitiveGeometryVolumeScaling() {
        PrimitiveGeometry cube = new PrimitiveGeometry("Cube", 12, 0.2f);
        assertFalse(cube.isCompoundModel());
        assertEquals(0.008f, cube.getPhysicalBoundingVolume(), 1e-5f);

        cube.setScaleMultiplier(2.0f);
        assertEquals(0.016f, cube.getPhysicalBoundingVolume(), 1e-5f);
    }

    @Test
    public void testCompoundGeometryAggregatesSubComponents() {
        CompoundGeometry chair = new CompoundGeometry("Chair", 200);
        chair.addSubComponent(new PrimitiveGeometry("Seat", 12, 0.2f));
        chair.addSubComponent(new PrimitiveGeometry("Back", 12, 0.1f));
        assertTrue(chair.isCompoundModel());
        assertEquals(2, chair.getSubComponents().size());
        assertEquals(0.009f, chair.getPhysicalBoundingVolume(), 1e-5f);
    }

    @Test
    public void testObjectRenderableFactorySpecsForAllTypes() {
        for (ArObjectType type : ArObjectType.values()) {
            ARGeometry spec = ObjectRenderableFactory.buildGeometrySpec(type, 1.5f);
            assertNotNull(spec);
            assertTrue(spec.getPhysicalBoundingVolume() > 0f);
        }
    }

    @Test
    public void testCustomExceptionHierarchy() {
        ARCustomException dbEx = new DatabaseOperationException("SQL failure");
        ARCustomException planeEx = new SurfaceNotDetectedException("No plane");
        assertTrue(dbEx instanceof ARCustomException);
        assertTrue(planeEx instanceof ARCustomException);
        assertEquals("SQL failure", dbEx.getMessage());
    }

    @Test
    public void testDatabaseRecordsIntegrity() {
        SceneRecord scene = new SceneRecord("Room 1", 1700000000L, 2);
        PlacedObjectRecord obj = new PlacedObjectRecord(1L, "CHAIR", 0.1f, 0.0f, -0.5f, 45f, 1.2f);
        assertEquals("Room 1", scene.getSceneName());
        assertEquals(2, scene.getObjectCount());
        assertEquals("CHAIR", obj.getObjectType());
        assertEquals(1.2f, obj.getScale(), 1e-5f);
    }
}
