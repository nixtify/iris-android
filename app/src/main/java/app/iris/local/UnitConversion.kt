package app.iris.local

object UnitConversion {
    private data class UnitDef(val dimension: String, val scale: Double, val offset: Double = 0.0)
    private val units = buildMap {
        fun unit(names: String, dimension: String, scale: Double, offset: Double = 0.0) = names.split('|').forEach { put(it, UnitDef(dimension, scale, offset)) }
        unit("m|meter|metern|metre|meters|metres", "length", 1.0); unit("km|kilometer|kilometern|kilometres|kilometers", "length", 1000.0)
        unit("cm|zentimeter|zentimetern|centimeter|centimeters", "length", .01); unit("mm|millimeter|millimeters", "length", .001)
        unit("mi|meilen|meile|miles|mile", "length", 1609.344); unit("in|zoll|inch|inches", "length", .0254); unit("ft|fuß|feet|foot", "length", .3048)
        unit("yd|yard|yards", "length", .9144)
        unit("kg|kilogramm|kilogram|kilograms", "mass", 1000.0); unit("g|gramm|gram|grams", "mass", 1.0)
        unit("pound|pounds|lb|lbs", "mass", 453.59237); unit("pfund", "mass", 500.0)
        unit("oz|unze|unzen|ounce|ounces", "mass", 28.349523125); unit("t|tonne|tonnen|tonnes", "mass", 1_000_000.0)
        unit("l|liter|litre|liters|litres", "volume", 1.0); unit("ml|milliliter|millilitre|milliliters", "volume", .001)
        unit("gal|gallon|gallons", "volume", 3.785411784); unit("cup|cups", "volume", .2365882365)
        unit("kilometerprostunde|kmh", "speed", 1.0/3.6); unit("mph", "speed", .44704)
        unit("meterprosekunde", "speed", 1.0); unit("kn|knoten|knots", "speed", 1852.0/3600)
        unit("sekunden|sekunde|seconds|second", "time", 1.0); unit("minuten|minute|minutes", "time", 60.0); unit("stunden|stunde|hours|hour", "time", 3600.0)
        unit("celsius", "temp", 1.0, 273.15); unit("kelvin", "temp", 1.0); unit("fahrenheit", "temp", 5.0/9.0, 255.3722222222222)
    }
    fun convert(value: Double, from: String, to: String): Double? {
        val a = units[from.lowercase()] ?: return null
        val b = units[to.lowercase()] ?: return null
        if (a.dimension != b.dimension || !value.isFinite()) return null
        return ((value * a.scale + a.offset - b.offset) / b.scale).takeIf { it.isFinite() }
    }
}
