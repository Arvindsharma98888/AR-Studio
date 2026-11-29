package com.arstudio.servlet;

import com.arstudio.backend.db.AssetEntity;
import com.arstudio.backend.db.BackendDatabaseException;
import com.arstudio.backend.db.DatabaseManager;
import com.arstudio.backend.db.ProjectEntity;
import com.arstudio.backend.db.SceneRepository;
import com.arstudio.backend.db.UserEntity;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;

/**
 * Servlet handling validated custom 3D model asset uploads (.glb / .gltf) with
 * magic-byte/JSON checks, size limits, and path-traversal protection (/api/assets).
 */
@WebServlet(name = "AssetServlet", urlPatterns = {"/api/assets"})
public class AssetServlet extends HttpServlet {

    private static final int MAX_ASSET_BYTES = 3 * 1024 * 1024;
    private final SceneRepository repository;
    private final Path uploadDir;

    public AssetServlet() {
        this(DatabaseManager.getInstance(), Path.of("ar_studio_uploads"));
    }

    public AssetServlet(SceneRepository repository, Path uploadDir) {
        this.repository = repository;
        this.uploadDir = uploadDir.toAbsolutePath().normalize();
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        ServletSupport.configureJsonHeaders(resp);
        UserEntity caller = ServletSupport.requireAuthenticatedUser(req, resp, repository);
        if (caller == null) return;
        String downloadIdParam = req.getParameter("downloadId");
        if (downloadIdParam == null || downloadIdParam.isBlank()) {
            downloadIdParam = req.getParameter("id");
        }
        if (downloadIdParam != null && !downloadIdParam.isBlank()) {
            long id = ServletSupport.parsePositiveId(downloadIdParam);
            if (id <= 0) {
                resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
                resp.getWriter().write("{\"error\":\"Invalid asset id\"}");
                return;
            }
            try {
                AssetEntity asset = repository.findAssetById(id);
                if (asset == null) {
                    resp.setStatus(HttpServletResponse.SC_NOT_FOUND);
                    resp.getWriter().write("{\"error\":\"Asset not found\"}");
                    return;
                }
                if (ServletSupport.requireOwnedProject(asset.getProjectId(), caller, resp, repository) == null) return;
                Path file = Path.of(asset.getStoragePath()).toAbsolutePath().normalize();
                if (!file.startsWith(uploadDir) || !Files.exists(file)) {
                    resp.setStatus(HttpServletResponse.SC_NOT_FOUND);
                    resp.getWriter().write("{\"error\":\"Stored asset file missing\"}");
                    return;
                }
                String payload = Files.readString(file, StandardCharsets.UTF_8);
                resp.setStatus(HttpServletResponse.SC_OK);
                resp.getWriter().write("{\"id\":" + asset.getId()
                        + ",\"assetName\":\"" + JsonUtil.escape(asset.getAssetName())
                        + "\",\"fileName\":\"" + JsonUtil.escape(asset.getFileName())
                        + "\",\"mimeType\":\"" + JsonUtil.escape(asset.getMimeType())
                        + "\",\"dataBase64\":\"" + payload + "\"}");
                return;
            } catch (BackendDatabaseException e) {
                resp.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
                resp.getWriter().write("{\"error\":\"Internal asset error\"}");
                return;
            }
        }

        String projParam = req.getParameter("projectId");
        long pid = (projParam != null && !projParam.isBlank()) ? ServletSupport.parsePositiveId(projParam) : 0L;
        try (PrintWriter out = resp.getWriter()) {
            if (pid > 0) {
                if (ServletSupport.requireOwnedProject(pid, caller, resp, repository) == null) return;
                resp.setStatus(HttpServletResponse.SC_OK);
                out.write(JsonUtil.assetsToJson(repository.listAssets(pid)));
            } else {
                java.util.List<AssetEntity> owned = new java.util.ArrayList<>();
                for (ProjectEntity p : repository.listProjectsForUser(caller.getId(), "", "updated")) {
                    owned.addAll(repository.listAssets(p.getId()));
                }
                resp.setStatus(HttpServletResponse.SC_OK);
                out.write(JsonUtil.assetsToJson(owned));
            }
        } catch (BackendDatabaseException e) {
            resp.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            resp.getWriter().write("{\"error\":\"Internal database error\"}");
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        ServletSupport.configureJsonHeaders(resp);
        UserEntity caller = ServletSupport.requireAuthenticatedUser(req, resp, repository);
        if (caller == null) return;
        try (PrintWriter out = resp.getWriter()) {
            String body = ServletSupport.readBody(req);
            Map<String, Object> root = JsonUtil.parseObject(body);
            long projectId = JsonUtil.getLong(root, "projectId", 1L);
            if (ServletSupport.requireOwnedProject(projectId, caller, resp, repository) == null) return;
            String assetName = JsonUtil.getString(root, "assetName", "").trim();
            String rawFileName = JsonUtil.getString(root, "fileName", "").trim();
            String dataBase64 = JsonUtil.getString(root, "dataBase64", "").trim();

            if (assetName.isEmpty() || rawFileName.isEmpty() || dataBase64.isEmpty()) {
                throw new IllegalArgumentException("assetName, fileName, and dataBase64 are required");
            }
            String cleanName = Path.of(rawFileName).getFileName().toString().replaceAll("[^a-zA-Z0-9._-]", "_");
            String lower = cleanName.toLowerCase();
            if (!lower.endsWith(".glb") && !lower.endsWith(".gltf")) {
                throw new IllegalArgumentException("Only .glb and .gltf 3D model uploads are permitted");
            }

            byte[] bytes;
            try {
                bytes = Base64.getDecoder().decode(dataBase64);
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("Invalid base64 asset payload");
            }
            if (bytes.length == 0 || bytes.length > MAX_ASSET_BYTES) {
                throw new IllegalArgumentException("Asset binary size must be between 1 byte and 3 MB");
            }

            String mimeType;
            if (lower.endsWith(".glb")) {
                if (bytes.length < 12 || bytes[0] != 'g' || bytes[1] != 'l' || bytes[2] != 'T' || bytes[3] != 'F') {
                    throw new IllegalArgumentException("Invalid GLB header (missing 'glTF' magic bytes)");
                }
                mimeType = "model/gltf-binary";
            } else {
                String txt = new String(bytes, StandardCharsets.UTF_8).replace("\uFEFF", "").trim();
                try {
                    Map<String, Object> parsedGltf = JsonUtil.parseObject(txt);
                    if (parsedGltf.isEmpty()) {
                        throw new IllegalArgumentException("Empty GLTF JSON payload");
                    }
                } catch (IllegalArgumentException e) {
                    throw new IllegalArgumentException("Invalid GLTF JSON structure: " + e.getMessage());
                }
                mimeType = "model/gltf+json";
            }

            Files.createDirectories(uploadDir);
            String safeFile = UUID.randomUUID() + "_" + cleanName + ".b64";
            Path target = uploadDir.resolve(safeFile).normalize();
            if (!target.startsWith(uploadDir)) {
                throw new IllegalArgumentException("Unsafe asset storage path rejected");
            }
            Files.writeString(target, dataBase64, StandardCharsets.UTF_8);

            AssetEntity saved = repository.saveAsset(new AssetEntity(
                    0, projectId, assetName, cleanName, mimeType, bytes.length, target.toString(), System.currentTimeMillis()
            ));
            resp.setStatus(HttpServletResponse.SC_CREATED);
            out.write(JsonUtil.assetToJson(saved));
        } catch (IllegalArgumentException | BackendDatabaseException e) {
            resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            resp.getWriter().write("{\"error\":\"" + JsonUtil.escape(e.getMessage()) + "\"}");
        }
    }

    @Override
    protected void doDelete(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        ServletSupport.configureJsonHeaders(resp);
        UserEntity caller = ServletSupport.requireAuthenticatedUser(req, resp, repository);
        if (caller == null) return;
        long id = ServletSupport.parsePositiveId(req.getParameter("id"));
        try (PrintWriter out = resp.getWriter()) {
            if (id <= 0) {
                resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
                out.write("{\"error\":\"Invalid asset id\"}");
                return;
            }
            AssetEntity asset = repository.findAssetById(id);
            if (asset == null) {
                resp.setStatus(HttpServletResponse.SC_NOT_FOUND);
                out.write("{\"error\":\"Asset not found\"}");
                return;
            }
            if (ServletSupport.requireOwnedProject(asset.getProjectId(), caller, resp, repository) == null) return;
            repository.deleteAssetById(id);
            try {
                Path file = Path.of(asset.getStoragePath()).toAbsolutePath().normalize();
                if (file.startsWith(uploadDir)) Files.deleteIfExists(file);
            } catch (Exception ignored) {
            }
            resp.setStatus(HttpServletResponse.SC_OK);
            out.write("{\"deleted\":true,\"id\":" + id + "}");
        } catch (BackendDatabaseException e) {
            resp.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            resp.getWriter().write("{\"error\":\"Internal database error\"}");
        }
    }
}
