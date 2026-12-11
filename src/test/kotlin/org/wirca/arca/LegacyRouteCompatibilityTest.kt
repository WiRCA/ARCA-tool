package org.wirca.arca

import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.wirca.arca.cause.CauseController
import org.wirca.arca.cause.CorrectionController
import org.wirca.arca.monitoring.MonitoringController
import org.wirca.arca.rcacase.LegacyRcaCaseCreationController
import org.wirca.arca.user.UserController
import org.wirca.arca.web.AboutController
import org.wirca.arca.web.ContactController
import org.wirca.arca.web.HelpController
import org.wirca.arca.web.IndexPageController

class LegacyRouteCompatibilityTest {
    @Test
    fun `legacy RCA case creation route supports get and post`() {
        val controller = LegacyRcaCaseCreationController::class.java
        val getPath = controller.getMethod(
            "createForm",
            jakarta.servlet.http.HttpServletRequest::class.java,
            org.springframework.ui.Model::class.java,
        ).getAnnotation(GetMapping::class.java).value
        val postPath = controller.getMethod(
            "create",
            org.springframework.util.MultiValueMap::class.java,
            org.springframework.ui.Model::class.java,
        ).getAnnotation(PostMapping::class.java).value

        assertTrue(getPath.contains("/CreateRCACase"))
        assertTrue(postPath.contains("/CreateRCACase"))
    }

    @Test
    fun `legacy Play action URLs remain mapped for migrated page and monitoring actions`() {
        assertTrue(getPaths(IndexPageController::class.java, "index").contains("/IndexPageController/index"))
        assertTrue(getPaths(UserController::class.java, "userIndex").contains("/UserController/index"))
        assertTrue(getPaths(AboutController::class.java, "index").contains("/AboutController/index"))
        assertTrue(getPaths(ContactController::class.java, "index").contains("/ContactController/index"))
        assertTrue(getPaths(HelpController::class.java, "index").contains("/HelpController/index"))
        assertTrue(getPaths(MonitoringController::class.java, "caseSelecting").contains("/MonitoringController/rcaCaseSelecting"))
        assertTrue(getPaths(MonitoringController::class.java, "dimensionDiagram").contains("/MonitoringController/dimensionDiagram"))
        assertTrue(getPaths(MonitoringController::class.java, "classificationTable").contains("/MonitoringController/classificationTable"))
        assertTrue(getPaths(MonitoringController::class.java, "causesAndCorrections").contains("/MonitoringController/causesAndCorrections"))
        assertTrue(
            MonitoringController::class.java.getMethod(
                "legacyChangeCauseStatus",
                Long::class.javaPrimitiveType,
                String::class.java,
            ).getAnnotation(PostMapping::class.java).value.contains("/MonitoringController/changeCauseStatus")
        )
        assertTrue(
            MonitoringController::class.java.getMethod(
                "legacyChangeCauseStatus",
                Long::class.javaPrimitiveType,
                String::class.java,
            ).parameterAnnotations.flatten().filterIsInstance<org.springframework.web.bind.annotation.RequestParam>()
                .map { it.value }.containsAll(listOf("causeId", "statusOfCause"))
        )
        assertTrue(
            MonitoringController::class.java.getMethod(
                "legacyChangeCauseStatus",
                Long::class.javaPrimitiveType,
                String::class.java,
            ).isAnnotationPresent(org.springframework.web.bind.annotation.ResponseBody::class.java)
        )
        assertTrue(
            MonitoringController::class.java.getMethod(
                "legacyChangeCorrectionStatus",
                Long::class.javaPrimitiveType,
                String::class.java,
            ).getAnnotation(PostMapping::class.java).value.contains("/MonitoringController/changeCorrectionStatus")
        )
        assertTrue(
            MonitoringController::class.java.getMethod(
                "legacyChangeCorrectionStatus",
                Long::class.javaPrimitiveType,
                String::class.java,
            ).parameterAnnotations.flatten().filterIsInstance<org.springframework.web.bind.annotation.RequestParam>()
                .map { it.value }.containsAll(listOf("correctionId", "statusOfCorrection"))
        )
        assertTrue(
            MonitoringController::class.java.getMethod(
                "legacyChangeCorrectionStatus",
                Long::class.javaPrimitiveType,
                String::class.java,
            ).isAnnotationPresent(org.springframework.web.bind.annotation.ResponseBody::class.java)
        )
        assertTrue(
            CorrectionController::class.java.getMethod("legacyLike", Long::class.javaPrimitiveType)
                .getAnnotation(PostMapping::class.java).value.contains("/CorrectionController/like")
        )
        assertTrue(
            CorrectionController::class.java.getMethod("legacyDislike", Long::class.javaPrimitiveType)
                .getAnnotation(PostMapping::class.java).value.contains("/CorrectionController/dislike")
        )
        assertTrue(
            CauseController::class.java.getMethod(
                "legacyRenameCause",
                Long::class.javaPrimitiveType,
                String::class.java,
            ).getAnnotation(PostMapping::class.java).value.contains("/CauseController/renameCause")
        )
    }

    private fun getPaths(controller: Class<*>, methodName: String): List<String> =
        controller.methods.first { it.name == methodName }.getAnnotation(GetMapping::class.java).value.toList()
}
