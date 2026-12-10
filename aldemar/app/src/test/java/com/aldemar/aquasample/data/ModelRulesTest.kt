package com.aldemar.aquasample.data

import com.aldemar.aquasample.data.local.accessibility.FontSizeScale
import com.aldemar.aquasample.data.model.SampleStatus
import com.aldemar.aquasample.data.model.UserRole
import com.aldemar.aquasample.data.repository.RolePolicy
import com.aldemar.aquasample.ui.viewmodel.SampleFormat
import org.junit.Assert.*
import org.junit.Test

class ModelRulesTest {
    @Test fun analystCanConsultDashboardAndExportButNeverCreateOrReview() {
        val a = UserRole.ANALYST
        assertTrue(a.canViewHistory && a.canViewDashboard && a.canExport)
        assertFalse(a.canCreateSamples)
        assertFalse(a.canReview)
    }
    @Test fun onlyOperatorCreatesAndOnlySupervisorReviews() {
        assertEquals(listOf(UserRole.OPERATOR, UserRole.ADMIN), UserRole.entries.filter { it.canCreateSamples })
        assertEquals(listOf(UserRole.SUPERVISOR, UserRole.ADMIN), UserRole.entries.filter { it.canReview })
        assertFalse(UserRole.OPERATOR.canExport)
    }
    @Test fun unknownRoleNameFallsBackToLeastPrivilege() {
        assertEquals(UserRole.OPERATOR, UserRole.fromName(null))
        assertEquals(UserRole.OPERATOR, UserRole.fromName("admin"))
        assertEquals(UserRole.ANALYST, UserRole.fromName("ANALYST"))
    }
    @Test fun trustedClaimGrantsAnalystOnlyOnExactMatch() {
        assertEquals(UserRole.ANALYST, RolePolicy.fromClaims(mapOf("role" to "ANALYST")))
        assertEquals(UserRole.OPERATOR, RolePolicy.fromClaims(mapOf("role" to "analyst")))
    }
    @Test fun specificEmailsMapToCorrectRoles() {
        assertEquals(UserRole.SUPERVISOR, RolePolicy.fromClaims(emptyMap(), "anto.supervisor@aldemar.cl"))
        assertEquals(UserRole.SUPERVISOR, RolePolicy.fromClaims(emptyMap(), "ANTO.RIVAS@DUOCUC.CL"))
        assertEquals(UserRole.ANALYST, RolePolicy.fromClaims(emptyMap(), "analista@aldemar.cl"))
    }
    @Test fun adminHasFullPermissionsAndExclusivePermissionManagement() {
        val a = UserRole.ADMIN
        assertTrue(a.canCreateSamples && a.canReview && a.canViewHistory && a.canViewDashboard && a.canExport && a.canManagePermissions)
        assertEquals(listOf(UserRole.ADMIN), UserRole.entries.filter { it.canManagePermissions })
        assertEquals("Administrador", a.label)
        assertEquals("Admin", a.shortLabel)
        assertEquals(UserRole.ADMIN, UserRole.fromName("ADMIN"))
        assertEquals(UserRole.ADMIN, RolePolicy.fromClaims(mapOf("role" to "ADMIN")))
        assertTrue(UserRole.permissionsOf(a).all { it.second })
        assertEquals(6, UserRole.permissionsOf(UserRole.OPERATOR).size)
        assertFalse(UserRole.permissionsOf(UserRole.OPERATOR).last().second)
    }
    @Test fun fontSizeScaleSmallExists() {
        assertNotNull(FontSizeScale.fromName("SMALL"))
        assertEquals(0.85f, FontSizeScale.SMALL.scale)
    }
    @Test fun legacyStatusNamesMapToNewReviewStates() {
        assertEquals(SampleStatus.PENDIENTE_REVISION, SampleStatus.fromString("PENDIENTE"))
        assertEquals(SampleStatus.VALIDADA, SampleStatus.fromString("VALIDADO"))
        assertEquals(SampleStatus.OBSERVADA, SampleStatus.fromString("OBSERVADO"))
        assertEquals(SampleStatus.CORREGIDA, SampleStatus.fromString("corregida"))
    }
    @Test fun centimetersParseOnlyWholePositiveNumbersInRange() {
        assertEquals(100, SampleFormat.parseCm("100"))
        assertEquals(150, SampleFormat.parseCm(" 150 "))
        assertEquals(1, SampleFormat.parseCm("1"))
        assertEquals(SampleFormat.MAX_LENGTH_CM, SampleFormat.parseCm("100000"))
        for (bad in listOf("", "abc", "0", "-1", "1.5", "1,5", "NaN", "1e3", "100001", "99999999999"))
            assertNull("accepted: $bad", SampleFormat.parseCm(bad))
    }
    @Test fun lengthLabelShowsCentimeters() {
        assertEquals("1 m (100 cm)", SampleFormat.lengthLabel(100))
        assertEquals("150 cm", SampleFormat.lengthLabel(150))
    }
}
