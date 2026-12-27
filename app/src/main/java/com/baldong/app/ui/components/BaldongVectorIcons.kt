package com.baldong.app.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * 발자국동행 앱 전용 경량 벡터 아이콘 세트 (iOS SF Symbols 1:1 매칭, 외부 아이콘 라이브러리 의존성 없음)
 */
object BaldongIcons {

    val Home: ImageVector by lazy {
        ImageVector.Builder(
            name = "BaldongHome",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(11.3f, 3.2f)
                curveTo(11.7f, 2.85f, 12.3f, 2.85f, 12.7f, 3.2f)
                lineTo(20.6f, 10.1f)
                curveTo(21.15f, 10.58f, 20.81f, 11.5f, 20.08f, 11.5f)
                horizontalLineTo(19f)
                verticalLineTo(19.5f)
                curveTo(19f, 20.33f, 18.33f, 21f, 17.5f, 21f)
                horizontalLineTo(14.5f)
                curveTo(13.95f, 21f, 13.5f, 20.55f, 13.5f, 20f)
                verticalLineTo(15.5f)
                curveTo(13.5f, 14.95f, 13.05f, 14.5f, 12.5f, 14.5f)
                horizontalLineTo(11.5f)
                curveTo(10.95f, 14.5f, 10.5f, 14.95f, 10.5f, 15.5f)
                verticalLineTo(20f)
                curveTo(10.5f, 20.55f, 10.05f, 21f, 9.5f, 21f)
                horizontalLineTo(6.5f)
                curveTo(5.67f, 21f, 5f, 20.33f, 5f, 19.5f)
                verticalLineTo(11.5f)
                horizontalLineTo(3.92f)
                curveTo(3.19f, 11.5f, 2.85f, 10.58f, 3.4f, 10.1f)
                close()
            }
        }.build()
    }

    val History: ImageVector by lazy {
        ImageVector.Builder(
            name = "BaldongHistory",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(6f, 4f)
                horizontalLineTo(18f)
                curveTo(19.1f, 4f, 20f, 4.9f, 20f, 6f)
                verticalLineTo(18f)
                curveTo(20f, 19.1f, 19.1f, 20f, 18f, 20f)
                horizontalLineTo(6f)
                curveTo(4.9f, 20f, 4f, 19.1f, 4f, 18f)
                verticalLineTo(6f)
                curveTo(4f, 4.9f, 4.9f, 4f, 6f, 4f)
                close()
            }
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(8f, 9f)
                horizontalLineTo(16f)
                moveTo(8f, 13f)
                horizontalLineTo(16f)
                moveTo(8f, 17f)
                horizontalLineTo(13f)
            }
        }.build()
    }

    val Paw: ImageVector by lazy {
        ImageVector.Builder(
            name = "BaldongPaw",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            // 발가락 4개
            path(fill = SolidColor(Color.Black)) {
                // 왼쪽 바깥
                moveTo(5.5f, 11.2f)
                curveTo(6.7f, 11.2f, 7.6f, 10.1f, 7.6f, 8.8f)
                curveTo(7.6f, 7.5f, 6.7f, 6.5f, 5.5f, 6.5f)
                curveTo(4.3f, 6.5f, 3.4f, 7.5f, 3.4f, 8.8f)
                curveTo(3.4f, 10.1f, 4.3f, 11.2f, 5.5f, 11.2f)
                close()
                // 왼쪽 안쪽
                moveTo(9.6f, 8.4f)
                curveTo(10.8f, 8.4f, 11.7f, 7.3f, 11.7f, 6.0f)
                curveTo(11.7f, 4.7f, 10.8f, 3.6f, 9.6f, 3.6f)
                curveTo(8.4f, 3.6f, 7.5f, 4.7f, 7.5f, 6.0f)
                curveTo(7.5f, 7.3f, 8.4f, 8.4f, 9.6f, 8.4f)
                close()
                // 오른쪽 안쪽
                moveTo(14.4f, 8.4f)
                curveTo(15.6f, 8.4f, 16.5f, 7.3f, 16.5f, 6.0f)
                curveTo(16.5f, 4.7f, 15.6f, 3.6f, 14.4f, 3.6f)
                curveTo(13.2f, 3.6f, 12.3f, 4.7f, 12.3f, 6.0f)
                curveTo(12.3f, 7.3f, 13.2f, 8.4f, 14.4f, 8.4f)
                close()
                // 오른쪽 바깥
                moveTo(18.5f, 11.2f)
                curveTo(19.7f, 11.2f, 20.6f, 10.1f, 20.6f, 8.8f)
                curveTo(20.6f, 7.5f, 19.7f, 6.5f, 18.5f, 6.5f)
                curveTo(17.3f, 6.5f, 16.4f, 7.5f, 16.4f, 8.8f)
                curveTo(16.4f, 10.1f, 17.3f, 11.2f, 18.5f, 11.2f)
                close()
                // 중앙 발바닥 패드
                moveTo(12f, 11.2f)
                curveTo(8.9f, 11.2f, 6.6f, 14.2f, 6.6f, 16.8f)
                curveTo(6.6f, 18.9f, 8.2f, 20.3f, 10.1f, 20.3f)
                curveTo(11.0f, 20.3f, 11.5f, 19.8f, 12f, 19.8f)
                curveTo(12.5f, 19.8f, 13.0f, 20.3f, 13.9f, 20.3f)
                curveTo(15.8f, 20.3f, 17.4f, 18.9f, 17.4f, 16.8f)
                curveTo(17.4f, 14.2f, 15.1f, 11.2f, 12f, 11.2f)
                close()
            }
        }.build()
    }

    val Person: ImageVector by lazy {
        ImageVector.Builder(
            name = "BaldongPerson",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                // 머리
                moveTo(12f, 12f)
                curveTo(14.48f, 12f, 16.5f, 9.98f, 16.5f, 7.5f)
                curveTo(16.5f, 5.02f, 14.48f, 3f, 12f, 3f)
                curveTo(9.52f, 3f, 7.5f, 5.02f, 7.5f, 7.5f)
                curveTo(7.5f, 9.98f, 9.52f, 12f, 12f, 12f)
                close()
                // 어깨
                moveTo(12f, 14f)
                curveTo(7.8f, 14f, 4.5f, 16.4f, 4.5f, 19.3f)
                curveTo(4.5f, 20.24f, 5.26f, 21f, 6.2f, 21f)
                horizontalLineTo(17.8f)
                curveTo(18.74f, 21f, 19.5f, 20.24f, 19.5f, 19.3f)
                curveTo(19.5f, 16.4f, 16.2f, 14f, 12f, 14f)
                close()
            }
        }.build()
    }

    val Bell: ImageVector by lazy {
        ImageVector.Builder(
            name = "BaldongBell",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 22f)
                curveTo(13.2f, 22f, 14.15f, 21.1f, 14.2f, 19.9f)
                horizontalLineTo(9.8f)
                curveTo(9.85f, 21.1f, 10.8f, 22f, 12f, 22f)
                close()
                moveTo(18.5f, 16.5f)
                lineTo(17.5f, 15.3f)
                verticalLineTo(10.5f)
                curveTo(17.5f, 7.55f, 15.65f, 5.15f, 13f, 4.45f)
                verticalLineTo(3.5f)
                curveTo(13f, 2.95f, 12.55f, 2.5f, 12f, 2.5f)
                curveTo(11.45f, 2.5f, 11f, 2.95f, 11f, 3.5f)
                verticalLineTo(4.45f)
                curveTo(8.35f, 5.15f, 6.5f, 7.55f, 6.5f, 10.5f)
                verticalLineTo(15.3f)
                lineTo(5.5f, 16.5f)
                curveTo(4.95f, 17.15f, 5.42f, 18.2f, 6.27f, 18.2f)
                horizontalLineTo(17.73f)
                curveTo(18.58f, 18.2f, 19.05f, 17.15f, 18.5f, 16.5f)
                close()
            }
        }.build()
    }

    val FontSize: ImageVector by lazy {
        ImageVector.Builder(
            name = "BaldongFontSize",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.1f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                // 큰 T
                moveTo(3.5f, 6f)
                horizontalLineTo(14.5f)
                moveTo(9f, 6f)
                verticalLineTo(18.5f)
                // 작은 T
                moveTo(14.5f, 11.5f)
                horizontalLineTo(20.5f)
                moveTo(17.5f, 11.5f)
                verticalLineTo(18.5f)
            }
        }.build()
    }

    val VideoCam: ImageVector by lazy {
        ImageVector.Builder(
            name = "BaldongVideoCam",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(4.5f, 6.5f)
                horizontalLineTo(14.5f)
                curveTo(15.6f, 6.5f, 16.5f, 7.4f, 16.5f, 8.5f)
                verticalLineTo(10.2f)
                lineTo(20.1f, 7.6f)
                curveTo(20.75f, 7.12f, 21.65f, 7.59f, 21.65f, 8.4f)
                verticalLineTo(15.6f)
                curveTo(21.65f, 16.41f, 20.75f, 16.88f, 20.1f, 16.4f)
                lineTo(16.5f, 13.8f)
                verticalLineTo(15.5f)
                curveTo(16.5f, 16.6f, 15.6f, 17.5f, 14.5f, 17.5f)
                horizontalLineTo(4.5f)
                curveTo(3.4f, 17.5f, 2.5f, 16.6f, 2.5f, 15.5f)
                verticalLineTo(8.5f)
                curveTo(2.5f, 7.4f, 3.4f, 6.5f, 4.5f, 6.5f)
                close()
            }
        }.build()
    }

    val LocationPin: ImageVector by lazy {
        ImageVector.Builder(
            name = "BaldongLocationPin",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 2.5f)
                curveTo(8.13f, 2.5f, 5f, 5.63f, 5f, 9.5f)
                curveTo(5f, 14.6f, 11.1f, 20.7f, 11.35f, 20.95f)
                curveTo(11.71f, 21.3f, 12.29f, 21.3f, 12.65f, 20.95f)
                curveTo(12.9f, 20.7f, 19f, 14.6f, 19f, 9.5f)
                curveTo(19f, 5.63f, 15.87f, 2.5f, 12f, 2.5f)
                close()
                moveTo(12f, 12.2f)
                curveTo(10.51f, 12.2f, 9.3f, 10.99f, 9.3f, 9.5f)
                curveTo(9.3f, 8.01f, 10.51f, 6.8f, 12f, 6.8f)
                curveTo(13.49f, 6.8f, 14.7f, 8.01f, 14.7f, 9.5f)
                curveTo(14.7f, 10.99f, 13.49f, 12.2f, 12f, 12.2f)
                close()
            }
        }.build()
    }

    val ChatBubble: ImageVector by lazy {
        ImageVector.Builder(
            name = "BaldongChatBubble",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(4.5f, 4f)
                horizontalLineTo(19.5f)
                curveTo(20.6f, 4f, 21.5f, 4.9f, 21.5f, 6f)
                verticalLineTo(15.5f)
                curveTo(21.5f, 16.6f, 20.6f, 17.5f, 19.5f, 17.5f)
                horizontalLineTo(9.2f)
                lineTo(5.1f, 20.7f)
                curveTo(4.45f, 21.2f, 3.5f, 20.74f, 3.5f, 19.92f)
                verticalLineTo(17.5f)
                horizontalLineTo(4.5f)
                curveTo(3.4f, 17.5f, 2.5f, 16.6f, 2.5f, 15.5f)
                verticalLineTo(6f)
                curveTo(2.5f, 4.9f, 3.4f, 4f, 4.5f, 4f)
                close()
            }
        }.build()
    }

    val Phone: ImageVector by lazy {
        ImageVector.Builder(
            name = "BaldongPhone",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(6.62f, 10.79f)
                curveTo(8.06f, 13.62f, 10.38f, 15.93f, 13.21f, 17.38f)
                lineTo(15.41f, 15.18f)
                curveTo(15.68f, 14.91f, 16.08f, 14.82f, 16.43f, 14.94f)
                curveTo(17.55f, 15.31f, 18.76f, 15.51f, 20f, 15.51f)
                curveTo(20.55f, 15.51f, 21f, 15.96f, 21f, 16.51f)
                verticalLineTo(20f)
                curveTo(21f, 20.55f, 20.55f, 21f, 20f, 21f)
                curveTo(10.61f, 21f, 3f, 13.39f, 3f, 4f)
                curveTo(3f, 3.45f, 3.45f, 3f, 4f, 3f)
                horizontalLineTo(7.5f)
                curveTo(8.05f, 3f, 8.5f, 3.45f, 8.5f, 4f)
                curveTo(8.5f, 5.25f, 8.7f, 6.45f, 9.07f, 7.57f)
                curveTo(9.18f, 7.92f, 9.1f, 8.31f, 8.82f, 8.59f)
                close()
            }
        }.build()
    }
}
