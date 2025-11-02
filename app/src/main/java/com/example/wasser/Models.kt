package com.example.wasser

data class Metrics(
    val lmin: Double?,
    val t0: Double?,
    val t2: Double?,
    val pps: Int?,
    val tankCap: Double?,
    val tankLeft: Double?
)

data class LevelResponse(
    val dp: Double?,
    val dr: Double?,
    val tolGreen: Double?,
    val tolYellow: Double?
)
