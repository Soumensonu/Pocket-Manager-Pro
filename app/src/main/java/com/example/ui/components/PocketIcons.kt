package com.example.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.size

fun resolveIconVector(name: String?): ImageVector {
    return when (name?.lowercase()?.trim()) {
        "wallet" -> Icons.Default.AccountBalanceWallet
        "banknote" -> Icons.Default.Payments
        "landmark" -> Icons.Default.AccountBalance
        "smartphone" -> Icons.Default.Smartphone
        "credit-card" -> Icons.Default.CreditCard
        "tag" -> Icons.Default.LocalOffer
        "folder" -> Icons.Default.Folder
        "party-popper" -> Icons.Default.Celebration
        "utensils" -> Icons.Default.Restaurant
        "glass-water", "cup-soda" -> Icons.Default.LocalCafe
        "music" -> Icons.Default.MusicNote
        "sparkles" -> Icons.Default.AutoAwesome
        "gift" -> Icons.Default.CardGiftcard
        "shopping-basket", "shopping-cart" -> Icons.Default.ShoppingCart
        "sandwich" -> Icons.Default.Fastfood
        "shopping-bag" -> Icons.Default.ShoppingBag
        "shirt" -> Icons.Default.Checkroom
        "monitor", "laptop" -> Icons.Default.Laptop
        "sofa" -> Icons.Default.Weekend
        "car" -> Icons.Default.DirectionsCar
        "bus" -> Icons.Default.DirectionsBus
        "bike" -> Icons.Default.TwoWheeler
        "fuel" -> Icons.Default.LocalGasStation
        "bed" -> Icons.Default.Hotel
        "graduation-cap", "school" -> Icons.Default.School
        "book-open" -> Icons.Default.MenuBook
        "notebook-pen" -> Icons.Default.EditNote
        "heart-pulse", "stethoscope" -> Icons.Default.Favorite
        "pill", "flask-conical" -> Icons.Default.Medication
        "house", "home" -> Icons.Default.Home
        "zap" -> Icons.Default.Bolt
        "wifi" -> Icons.Default.Wifi
        "flame" -> Icons.Default.Whatshot
        "badge-dollar-sign", "coins" -> Icons.Default.MonetizationOn
        "briefcase" -> Icons.Default.Work
        "award", "shield-check" -> Icons.Default.VerifiedUser
        "code" -> Icons.Default.Code
        "repeat" -> Icons.Default.Repeat
        "store" -> Icons.Default.Storefront
        "package" -> Icons.Default.Inventory2
        "undo-2" -> Icons.AutoMirrored.Filled.Undo
        "users", "user" -> Icons.Default.Groups
        "trending-up", "arrow-up-right" -> Icons.AutoMirrored.Filled.TrendingUp
        "trending-down", "arrow-down-left" -> Icons.AutoMirrored.Filled.TrendingDown
        "arrow-left-right" -> Icons.Default.SwapHoriz
        "target" -> Icons.Default.TrackChanges
        "receipt" -> Icons.AutoMirrored.Filled.ReceiptLong
        else -> Icons.Default.LocalOffer
    }
}

@Composable
fun PocketIco(
    name: String?,
    modifier: Modifier = Modifier,
    size: Dp = 18.dp,
    tint: Color = Color.Unspecified,
    contentDescription: String? = name
) {
    Icon(
        imageVector = resolveIconVector(name),
        contentDescription = contentDescription,
        modifier = modifier.size(size),
        tint = tint
    )
}
