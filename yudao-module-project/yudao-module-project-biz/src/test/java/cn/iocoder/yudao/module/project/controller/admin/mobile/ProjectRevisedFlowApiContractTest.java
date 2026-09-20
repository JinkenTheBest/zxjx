package cn.iocoder.yudao.module.project.controller.admin.mobile;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Locale;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Static contract guard shared by the revised-flow backend adapters and H5 client.
 */
class ProjectRevisedFlowApiContractTest {

    private final Path repoRoot = findRepoRoot();

    @Test
    void shouldExposeOneFinishCommandAndHandoverReviewEndpoints() {
        String openApi = normalized("api/openapi.yaml");
        assertContainsAll(openApi,
                "/project/mobile/process-task/finish:",
                "/project/mobile/process-handover/page:",
                "/project/mobile/process-handover/get:",
                "/project/mobile/process-handover/approve:",
                "/project/mobile/process-handover/reject:",
                "processtaskfinishrequest:",
                "processhandoverreviewrequest:");
        assertFalse(openApi.contains("/project/mobile/process-handover/submit"),
                "Handover submission must remain part of process-task finish");
    }

    @Test
    void shouldFreezeAcceptanceAndInboundQuantityContracts() {
        String openApi = normalized("api/openapi.yaml");
        assertContainsAll(openApi,
                "/project/mobile/acceptance-record/capacity:",
                "/project/mobile/acceptance-record/inbound-capacity:",
                "/project/mobile/acceptance-record/page:",
                "/project/mobile/acceptance-record/get:",
                "/project/mobile/product-inbound/create:",
                "/project/mobile/product-inbound/get:",
                "/project/mobile/product-inbound/confirm:",
                "acceptancecapacityresponse:",
                "acceptedqty:", "remainingqty:",
                "acceptanceinboundcapacityresponse:",
                "qualifiedqty:", "inboundqty:", "availableqty:",
                "batchqty:",
                "productinboundrequest:", "acceptancerecordid:");
        assertFalse(openApi.contains("/project/mobile/acceptance-record/create:"),
                "Acceptance records must only be generated while processing a submitted application");
    }

    @Test
    void shouldExposeContractAssociationCommandsWithoutFinancialTotals() {
        String openApi = normalized("api/openapi.yaml");
        assertContainsAll(openApi,
                "/project/mobile/contract/page:",
                "/project/mobile/contract/get:",
                "/project/mobile/contract/create:",
                "/project/mobile/contract/update:",
                "/project/mobile/contract/void:",
                "/project/mobile/contract/bind:",
                "/project/mobile/contract/unbind:",
                "/project/mobile/contract/transfer:",
                "contractsaverequest:", "contractno:", "attachmenturls:",
                "contractresponse:", "projectids:",
                "contractbindrequest:", "contracttransferrequest:", "reasonrequest:");

        String contractResponse = section(openApi, "contractresponse:", "contractbindrequest:");
        for (String forbidden : Arrays.asList("amount:", "cost:", "revenue:", "receipt:",
                "profit:", "profitrate:", "financial")) {
            assertFalse(contractResponse.contains(forbidden),
                    "Contract response must not expose financial field: " + forbidden);
        }
    }

    @Test
    void shouldDocumentMobilePathsAndFailLoudErrorCodes() {
        String docs = normalized("docs/06_API_Spec.md");
        assertContainsAll(docs,
                "/admin-api/project/mobile/process-task/finish",
                "/admin-api/project/mobile/process-handover/page",
                "/admin-api/project/mobile/acceptance-record/capacity",
                "/admin-api/project/mobile/acceptance-record/inbound-capacity",
                "/admin-api/project/mobile/product-inbound/confirm",
                "/admin-api/project/mobile/contract/transfer",
                "1050100213", "1050100215",
                "1050400304", "1050400305", "1050200306",
                "1050401101", "1050401103", "1050401104",
                "合同不承载费用、成本、收入、回款、利润或利润率汇总");
        assertFalse(Pattern.compile("(?m)^\\|[^\\n]*/admin-api/project/mobile/process-handover/submit[^\\n]*\\|")
                        .matcher(docs).find(),
                "API endpoint tables must not publish an independent handover submit endpoint");
    }

    private String normalized(String relativePath) {
        Path file = repoRoot.resolve(relativePath);
        assertTrue(Files.exists(file), "Missing contract file: " + file);
        try {
            return new String(Files.readAllBytes(file), StandardCharsets.UTF_8)
                    .replace("`", "")
                    .replace("_", "")
                    .toLowerCase(Locale.ROOT);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to read " + file, ex);
        }
    }

    private String section(String text, String startToken, String endToken) {
        int start = text.indexOf(startToken);
        int end = text.indexOf(endToken, start + startToken.length());
        assertTrue(start >= 0 && end > start,
                "Cannot locate contract section between " + startToken + " and " + endToken);
        return text.substring(start, end);
    }

    private void assertContainsAll(String text, String... tokens) {
        Arrays.stream(tokens).forEach(token -> assertTrue(text.contains(token),
                "Missing API contract token: " + token));
    }

    private static Path findRepoRoot() {
        Path current = Paths.get("").toAbsolutePath();
        for (Path path : Arrays.asList(current, current.getParent(), current.getParent().getParent())) {
            if (path != null && Files.exists(path.resolve("api/openapi.yaml"))) {
                return path;
            }
        }
        throw new IllegalStateException("Cannot locate repository root from " + current);
    }

}
