package com.aldemar.aquasample

import kotlinx.serialization.Serializable

@Serializable
data class TodoItem(val id: Int, val name: String)
