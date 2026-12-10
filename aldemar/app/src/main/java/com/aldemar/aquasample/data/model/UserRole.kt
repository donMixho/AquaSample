package com.aldemar.aquasample.data.model

/**
 * Roles de usuario del caso ALDEMAR SpA y sus permisos.
 *
 * - OPERATOR: va a terreno, crea muestras (foto + conteo). No revisa.
 * - SUPERVISOR: revisa y emite dictamen; también consulta, ve dashboard y exporta.
 * - ANALYST: solo lectura analítica: historial, dashboard y exportación.
 *   No crea muestras ni aprueba/observa revisiones.
 * - ADMIN: permisos completos, incluida la gestión de permisos por rol.
 */
enum class UserRole(
    val label: String,
    val defaultUser: String,
    val canCreateSamples: Boolean = false,
    val canReview: Boolean = false,
    val canViewHistory: Boolean = true,
    val canViewDashboard: Boolean = false,
    val canExport: Boolean = false,
    val canManagePermissions: Boolean = false
) {
    OPERATOR("Operador de Muestreo", "Carlos Delgado", canCreateSamples = true),
    SUPERVISOR("Supervisor Técnico", "Marcelo Crisóstomo",
        canReview = true, canViewDashboard = true, canExport = true),
    ANALYST("Analista de Datos", "Valentina Rojas", canViewDashboard = true, canExport = true),
    ADMIN("Administrador", "Administrador ALDEMAR", canCreateSamples = true, canReview = true,
        canViewDashboard = true, canExport = true, canManagePermissions = true);

    /** Nombre corto para barras superiores y chips. */
    val shortLabel: String
        get() = when (this) { OPERATOR -> "Operador"; SUPERVISOR -> "Supervisor"; ANALYST -> "Analista"; ADMIN -> "Admin" }

    companion object {
        /** Valor exacto o, si no coincide (o es nulo), el rol de menor privilegio. */
        /** Matriz nombre de permiso → valor, para la vista de control de permisos. */
        fun permissionsOf(role: UserRole): List<Pair<String, Boolean>> = listOf(
            "Crear muestras" to role.canCreateSamples,
            "Revisar / dictaminar" to role.canReview,
            "Ver historial" to role.canViewHistory,
            "Ver dashboard" to role.canViewDashboard,
            "Exportar reportes" to role.canExport,
            "Gestionar permisos" to role.canManagePermissions
        )

        fun fromName(value: String?): UserRole = entries.firstOrNull { it.name == value } ?: OPERATOR
    }
}
