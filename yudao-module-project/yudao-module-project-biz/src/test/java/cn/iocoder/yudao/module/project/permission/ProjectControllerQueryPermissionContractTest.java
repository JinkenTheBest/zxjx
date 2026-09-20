package cn.iocoder.yudao.module.project.permission;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProjectControllerQueryPermissionContractTest {

    private static final String CONTROLLER_ROOT =
            "yudao-module-project/yudao-module-project-biz/src/main/java/"
                    + "cn/iocoder/yudao/module/project/controller/admin";

    private final Path repoRoot = findRepoRoot();

    @Test
    void projectControllersShouldNotRequireQueryOperationPermission() throws IOException {
        List<String> queryGuards = new ArrayList<>();
        boolean hasWriteGuard = false;
        Path controllerRoot = repoRoot.resolve(CONTROLLER_ROOT);

        try (Stream<Path> files = Files.walk(controllerRoot)) {
            for (Path file : (Iterable<Path>) files
                    .filter(path -> path.toString().endsWith("Controller.java"))::iterator) {
                List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
                for (int index = 0; index < lines.size(); index++) {
                    String line = lines.get(index);
                    if (line.contains("@PreAuthorize") && line.contains(":query')")) {
                        queryGuards.add(repoRoot.relativize(file) + ":" + (index + 1));
                    }
                    if (line.contains("@PreAuthorize") && !line.contains(":query')")) {
                        hasWriteGuard = true;
                    }
                }
            }
        }

        assertTrue(queryGuards.isEmpty(), "Query operation guards must be removed: " + queryGuards);
        assertTrue(hasWriteGuard, "Controller scan must still find non-query operation guards");
    }

    @Test
    void controllerSourceRootShouldExist() {
        Path controllerRoot = repoRoot.resolve(CONTROLLER_ROOT);
        assertTrue(Files.isDirectory(controllerRoot), "Missing project controller root: " + controllerRoot);
        assertFalse(controllerRoot.toFile().listFiles() == null, "Project controller root must be readable");
    }

    private static Path findRepoRoot() {
        Path current = Paths.get("").toAbsolutePath();
        for (Path path : Arrays.asList(current, current.getParent(),
                current.getParent() == null ? null : current.getParent().getParent())) {
            if (path != null && Files.isDirectory(path.resolve(CONTROLLER_ROOT))) {
                return path;
            }
        }
        throw new IllegalStateException("Cannot locate repository root from " + current);
    }

}
