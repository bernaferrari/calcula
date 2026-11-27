package com.bernaferrari.calculator.ui.converter

import androidx.compose.runtime.Composable
import com.bernaferrari.calculator.domain.convert.MeasureUnit
import com.bernaferrari.calculator.resources.*
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun MeasureUnit.localizedName(): String {
    val resource = when (id) {
        "mm" -> Res.string.measure_mm
        "cm" -> Res.string.measure_cm
        "m" -> Res.string.measure_m
        "km" -> Res.string.measure_km
        "in" -> Res.string.measure_in
        "ft" -> Res.string.measure_ft
        "yd" -> Res.string.measure_yd
        "mi" -> Res.string.measure_mi
        "nmi" -> Res.string.measure_nmi
        "mg" -> Res.string.measure_mg
        "g" -> Res.string.measure_g
        "kg" -> Res.string.measure_kg
        "t" -> Res.string.measure_t
        "oz" -> Res.string.measure_oz
        "lb" -> Res.string.measure_lb
        "st" -> Res.string.measure_st
        "c" -> Res.string.measure_c
        "f" -> Res.string.measure_f
        "k" -> Res.string.measure_k
        "cm2" -> Res.string.measure_cm2
        "m2" -> Res.string.measure_m2
        "ha" -> Res.string.measure_ha
        "km2" -> Res.string.measure_km2
        "ft2" -> Res.string.measure_ft2
        "ac" -> Res.string.measure_ac
        "mi2" -> Res.string.measure_mi2
        "ml" -> Res.string.measure_ml
        "l" -> Res.string.measure_l
        "m3" -> Res.string.measure_m3
        "floz" -> Res.string.measure_floz
        "cup" -> Res.string.measure_cup
        "gal" -> Res.string.measure_gal
        "mps" -> Res.string.measure_mps
        "kmh" -> Res.string.measure_kmh
        "mph" -> Res.string.measure_mph
        "kn" -> Res.string.measure_kn
        "ms" -> Res.string.measure_ms
        "s" -> Res.string.measure_s
        "min" -> Res.string.measure_min
        "h" -> Res.string.measure_h
        "d" -> Res.string.measure_d
        "wk" -> Res.string.measure_wk
        "yr" -> Res.string.measure_yr
        "b" -> Res.string.measure_bit
        "B" -> Res.string.measure_byte
        "KB" -> Res.string.measure_kb
        "MB" -> Res.string.measure_mb
        "GB" -> Res.string.measure_gb
        "TB" -> Res.string.measure_tb
        "KiB" -> Res.string.measure_kib
        "MiB" -> Res.string.measure_mib
        "GiB" -> Res.string.measure_gib
        "J" -> Res.string.measure_j
        "kJ" -> Res.string.measure_kj
        "cal" -> Res.string.measure_cal
        "kcal" -> Res.string.measure_kcal
        "Wh" -> Res.string.measure_wh
        "kWh" -> Res.string.measure_kwh
        "Pa" -> Res.string.measure_pa
        "kPa" -> Res.string.measure_kpa
        "bar" -> Res.string.measure_bar
        "atm" -> Res.string.measure_atm
        "psi" -> Res.string.measure_psi
        "mmHg" -> Res.string.measure_mmhg
        else -> null
    }
    return if (resource == null) name else stringResource(resource)
}
