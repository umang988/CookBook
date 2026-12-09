package com.homecookbook.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.homecookbook.app.R

/** Phosphor icons (Light weight; *Bold* names are the Regular weight, for filled buttons). */
object CookIcons {
    val Book = R.drawable.ph_book_open_text
    val Settings = R.drawable.ph_gear_six
    val Search = R.drawable.ph_magnifying_glass
    val Plus = R.drawable.ph_plus
    val Close = R.drawable.ph_x
    val Back = R.drawable.ph_arrow_left
    val Saved = R.drawable.ph_check_circle
    val Edit = R.drawable.ph_pencil_simple
    val Delete = R.drawable.ph_trash
    val Serves = R.drawable.ph_users
    val Weight = R.drawable.ph_scales
    val AddPhoto = R.drawable.ph_camera_plus
    val Camera = R.drawable.ph_camera
    val Gallery = R.drawable.ph_image
    val DragHandle = R.drawable.ph_dots_six_vertical
    val Keyboard = R.drawable.ph_keyboard
    val Pot = R.drawable.ph_cooking_pot
    val List = R.drawable.ph_rows
    val Grid = R.drawable.ph_squares_four
    val BackUp = R.drawable.ph_cloud_arrow_up
    val Restore = R.drawable.ph_cloud_arrow_down
    val Info = R.drawable.ph_info
    val Enter = R.drawable.ph_arrow_elbow_down_left
    val Minus = R.drawable.ph_minus
    val CaretDown = R.drawable.ph_caret_down
    val Share = R.drawable.ph_share_network
    val ThemeAuto = R.drawable.ph_circle_half
    val ThemeLight = R.drawable.ph_sun
    val ThemeDark = R.drawable.ph_moon
    val Video = R.drawable.ph_youtube_logo
    val Pdf = R.drawable.ph_file_text
    val Heart = R.drawable.ph_heart
    /** Fill weight: a marked favourite. */
    val HeartFill = R.drawable.ph_heart_fill

    val NextBold = R.drawable.ph_arrow_right_regular
    val CheckBold = R.drawable.ph_check_regular
    val PlusBold = R.drawable.ph_plus_regular
    val MinusBold = R.drawable.ph_minus_regular

    val all: kotlin.collections.List<Int> = listOf(
        Book, Settings, Search, Plus, Close, Back, Saved, Edit, Delete, Serves, Weight, AddPhoto, Camera,
        Gallery, DragHandle, Keyboard, Pot, List, Grid, BackUp, Restore, Info, Enter, Minus, CaretDown, Share,
        ThemeAuto, ThemeLight, ThemeDark, Video, Pdf, Heart, HeartFill,
        NextBold, CheckBold, PlusBold, MinusBold,
    )
}

@Composable
fun CookIcon(
    @DrawableRes icon: Int,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    size: Dp = 22.dp,
) {
    Icon(painterResource(icon), contentDescription, modifier.size(size), tint)
}
