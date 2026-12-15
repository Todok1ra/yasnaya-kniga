package ru.yasnayakniga.reader.ui.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.yasnayakniga.reader.data.model.BookEntity
import ru.yasnayakniga.reader.ui.theme.LocalComfortTokens
import java.io.File
import kotlin.math.abs

private val coverPalettes = listOf(
    Pair(Color(0xFF2E6B5E), Color(0xFF1F4D44)),
    Pair(Color(0xFF8C5319), Color(0xFF63390E)),
    Pair(Color(0xFF2B5B84), Color(0xFF1B3C59)),
    Pair(Color(0xFF7B435B), Color(0xFF542B3D)),
    Pair(Color(0xFF4F6B3A), Color(0xFF344A24)),
    Pair(Color(0xFF6A533E), Color(0xFF493728))
)

@Composable
fun BookCoverThumbnail(
    book: BookEntity,
    modifier: Modifier = Modifier,
    width: Dp = 74.dp,
    height: Dp = 104.dp
) {
    val tokens = LocalComfortTokens.current
    val coverBitmap = remember(book.coverPath) {
        book.coverPath?.let { path ->
            val file = File(path)
            if (file.exists()) {
                runCatching { BitmapFactory.decodeFile(path)?.asImageBitmap() }.getOrNull()
            } else {
                null
            }
        }
    }

    val palette = remember(book.title) {
        coverPalettes[abs(book.title.hashCode()) % coverPalettes.size]
    }

    Surface(
        modifier = modifier
            .width(width)
            .height(height),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(tokens.cardBorderWidth, tokens.cardBorderColor),
        shadowElevation = 2.dp
    ) {
        if (coverBitmap != null) {
            Image(
                bitmap = coverBitmap,
                contentDescription = book.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(listOf(palette.first, palette.second))
                    )
                    .padding(8.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.28f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = book.bookFormat.displayName,
                            color = Color(0xFFFDF8EE),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = book.title,
                        color = Color(0xFFFDF8EE),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        lineHeight = 16.sp
                    )
                }
            }
        }
    }
}

@Composable
fun FormatBadge(
    formatName: String,
    modifier: Modifier = Modifier
) {
    val tokens = LocalComfortTokens.current
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(if (tokens.cardBorderWidth > 1.dp) 1.5.dp else 0.dp, tokens.cardBorderColor)
    ) {
        Text(
            text = formatName,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}
