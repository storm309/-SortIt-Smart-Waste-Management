package com.sortit.app.ui.theme

import androidx.compose.ui.graphics.Color

// SortIt Chocolaty Modern Palette
// Rich roasted cocoa, velvety dark chocolate, warm mocha, golden caramel, and silky cream
val SortItPrimary = Color(0xFF4E342E)       // Deep Rich Cocoa / Dark Chocolate
val SortItPrimaryLight = Color(0xFF6D4C41)  // Warm Mocha / Milk Chocolate
val SortItPrimaryDark = Color(0xFF2E1C14)   // Roasted Espresso Dark Chocolate
val SortItSecondary = Color(0xFF8D6E63)     // Creamy Hazelnut / Soft Cocoa
val SortItSecondaryDark = Color(0xFF5D4037) // Truffle Brown
val SortItAccent = Color(0xFFD97706)        // Golden Caramel / Honey Toffee

val SortItBackground = Color(0xFFFAF7F2)    // Silky Vanilla Cream / Latte Foam
val SortItSurface = Color(0xFFFFFFFF)       // Crisp Whipped Cream surface
val SortItSurfaceVariant = Color(0xFFF0EAE1) // Warm Latte container
val SortItError = Color(0xFFDC2626)

val SortItDarkBackground = Color(0xFF1B1412) // Roasted Espresso dark background
val SortItDarkSurface = Color(0xFF261D1A)    // Dark Chocolate Bar surface
val SortItDarkSurfaceVariant = Color(0xFF382B26) // Warm Dark Cocoa container
val SortItDarkPrimary = Color(0xFFD7CCC8)    // Whipped Cream highlight
val SortItDarkOnBackground = Color(0xFFF5EBE6)

// Category Accent Colors (Warm, vibrant, high-contrast)
val ColorOrganic = Color(0xFF5D4037)        // Rich Earth / Organic
val ColorRecyclable = Color(0xFF2563EB)     // Modern Royal Blue
val ColorPaper = Color(0xFF0284C7)          // Sky Cyan Blue
val ColorPlastic = Color(0xFFEA580C)        // Warm Amber Orange
val ColorGlass = Color(0xFF0D9488)          // Bright Teal
val ColorEWaste = Color(0xFFDC2626)         // Crimson Red
val ColorHazard = Color(0xFFE11D48)         // Rose Red

// Compatibility aliases for legacy screens
val Primary = SortItPrimary
val PrimaryLight = SortItPrimaryLight
val PrimaryDark = SortItPrimaryDark
val Secondary = SortItSecondary
val SecondaryDark = SortItSecondaryDark
val Background = SortItBackground
val Surface = SortItSurface
val Error = SortItError
val GradientStart = SortItPrimaryLight
val GradientEnd = SortItSecondary