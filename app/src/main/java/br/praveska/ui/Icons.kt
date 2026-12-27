package br.praveska.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path

/**
 * Ícones do app (R1): conjunto próprio em traço arredondado, no espírito
 * dos Material Symbols, sem depender da biblioteca material-icons (que
 * inflaria o APK sem minificação). Todos em grade 24×24, traço de 2,
 * cantos arredondados; a cor vem do `tint` do Icon, como nos ícones do
 * Material. Ícone sempre com rótulo nas ações principais; sozinho, só
 * com contentDescription.
 */
object PraveskaIcons {

    private fun icon(name: String, block: PathBuilder.() -> Unit): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
                pathFillType = PathFillType.NonZero,
                pathBuilder = block,
            )
        }.build()

    private fun PathBuilder.circle(cx: Float, cy: Float, r: Float) {
        moveTo(cx - r, cy)
        arcTo(r, r, 0f, false, true, cx + r, cy)
        arcTo(r, r, 0f, false, true, cx - r, cy)
        close()
    }

    private fun PathBuilder.roundRect(x: Float, y: Float, w: Float, h: Float, r: Float) {
        moveTo(x + r, y)
        lineTo(x + w - r, y)
        arcTo(r, r, 0f, false, true, x + w, y + r)
        lineTo(x + w, y + h - r)
        arcTo(r, r, 0f, false, true, x + w - r, y + h)
        lineTo(x + r, y + h)
        arcTo(r, r, 0f, false, true, x, y + h - r)
        lineTo(x, y + r)
        arcTo(r, r, 0f, false, true, x + r, y)
        close()
    }

    val Search: ImageVector = icon("Search") {
        circle(10.5f, 10.5f, 6.5f)
        moveTo(15.5f, 15.5f)
        lineTo(21f, 21f)
    }

    val Add: ImageVector = icon("Add") {
        moveTo(12f, 5f); lineTo(12f, 19f)
        moveTo(5f, 12f); lineTo(19f, 12f)
    }

    val Check: ImageVector = icon("Check") {
        moveTo(4.5f, 12.5f); lineTo(9.5f, 17.5f); lineTo(19.5f, 6.5f)
    }

    val Close: ImageVector = icon("Close") {
        moveTo(6f, 6f); lineTo(18f, 18f)
        moveTo(18f, 6f); lineTo(6f, 18f)
    }

    val MoreVert: ImageVector = icon("MoreVert") {
        circle(12f, 5f, 1.4f)
        circle(12f, 12f, 1.4f)
        circle(12f, 19f, 1.4f)
    }

    val ArrowBack: ImageVector = icon("ArrowBack") {
        moveTo(20f, 12f); lineTo(4f, 12f)
        moveTo(10f, 6f); lineTo(4f, 12f); lineTo(10f, 18f)
    }

    val ChevronRight: ImageVector = icon("ChevronRight") {
        moveTo(9f, 5f); lineTo(16f, 12f); lineTo(9f, 19f)
    }

    /** Folha de prova com linhas e bolhas — destino Avaliações. */
    val Description: ImageVector = icon("Description") {
        roundRect(5f, 3f, 14f, 18f, 2.5f)
        moveTo(8.5f, 8f); lineTo(15.5f, 8f)
        moveTo(8.5f, 12f); lineTo(15.5f, 12f)
        circle(9.5f, 16.5f, 1.3f)
        moveTo(12.5f, 16.5f); lineTo(15.5f, 16.5f)
    }

    /** Livro aberto — destino Banco de questões. */
    val Book: ImageVector = icon("Book") {
        moveTo(12f, 6f)
        curveTo(10f, 4.5f, 7f, 4f, 4f, 4.5f)
        lineTo(4f, 19.5f)
        curveTo(7f, 19f, 10f, 19.5f, 12f, 21f)
        curveTo(14f, 19.5f, 17f, 19f, 20f, 19.5f)
        lineTo(20f, 4.5f)
        curveTo(17f, 4f, 14f, 4.5f, 12f, 6f)
        close()
        moveTo(12f, 6f); lineTo(12f, 21f)
    }

    /** Câmera com marca de conferido — destino Correção. */
    val Camera: ImageVector = icon("Camera") {
        roundRect(3f, 7f, 18f, 13f, 3f)
        moveTo(8.5f, 7f); lineTo(10f, 4.5f); lineTo(14f, 4.5f); lineTo(15.5f, 7f)
        circle(12f, 13.5f, 3.6f)
        moveTo(10.3f, 13.5f); lineTo(11.6f, 14.8f); lineTo(14f, 12.2f)
    }

    /** Pessoas — destino Turmas. */
    val Groups: ImageVector = icon("Groups") {
        circle(9f, 8.5f, 3.2f)
        moveTo(3.5f, 20f)
        curveTo(3.5f, 16.5f, 6f, 14.8f, 9f, 14.8f)
        curveTo(12f, 14.8f, 14.5f, 16.5f, 14.5f, 20f)
        moveTo(15.5f, 5.8f)
        curveTo(17.3f, 6.3f, 18.5f, 7.8f, 18.5f, 9.6f)
        curveTo(18.5f, 11.2f, 17.6f, 12.5f, 16.2f, 13.2f)
        moveTo(16.8f, 15.2f)
        curveTo(19f, 15.8f, 20.5f, 17.5f, 20.5f, 20f)
    }

    val Person: ImageVector = icon("Person") {
        circle(12f, 8f, 3.6f)
        moveTo(5f, 20.5f)
        curveTo(5f, 16.8f, 8.1f, 14.8f, 12f, 14.8f)
        curveTo(15.9f, 14.8f, 19f, 16.8f, 19f, 20.5f)
    }

    /** Grade de blocos — destino Mais / Modelos. */
    val Layout: ImageVector = icon("Layout") {
        roundRect(4f, 4f, 7f, 7f, 2f)
        roundRect(13f, 4f, 7f, 7f, 2f)
        roundRect(4f, 13f, 7f, 7f, 2f)
        roundRect(13f, 13f, 7f, 7f, 2f)
    }

    val Settings: ImageVector = icon("Settings") {
        circle(12f, 12f, 3.2f)
        moveTo(12f, 3f); lineTo(12f, 5.6f)
        moveTo(12f, 18.4f); lineTo(12f, 21f)
        moveTo(3f, 12f); lineTo(5.6f, 12f)
        moveTo(18.4f, 12f); lineTo(21f, 12f)
        moveTo(5.6f, 5.6f); lineTo(7.5f, 7.5f)
        moveTo(16.5f, 16.5f); lineTo(18.4f, 18.4f)
        moveTo(18.4f, 5.6f); lineTo(16.5f, 7.5f)
        moveTo(7.5f, 16.5f); lineTo(5.6f, 18.4f)
    }

    val Help: ImageVector = icon("Help") {
        circle(12f, 12f, 9f)
        moveTo(9.6f, 9.4f)
        curveTo(9.8f, 7.9f, 10.9f, 7f, 12.2f, 7f)
        curveTo(13.7f, 7f, 14.7f, 8f, 14.7f, 9.3f)
        curveTo(14.7f, 11f, 12.2f, 11.4f, 12.2f, 13.4f)
        moveTo(12.2f, 16.8f); lineTo(12.2f, 16.9f)
    }

    val Info: ImageVector = icon("Info") {
        circle(12f, 12f, 9f)
        moveTo(12f, 11f); lineTo(12f, 16.5f)
        moveTo(12f, 7.4f); lineTo(12f, 7.5f)
    }

    val Delete: ImageVector = icon("Delete") {
        moveTo(4f, 6.5f); lineTo(20f, 6.5f)
        moveTo(9.5f, 6.5f); lineTo(10.2f, 4f); lineTo(13.8f, 4f); lineTo(14.5f, 6.5f)
        moveTo(6.5f, 6.5f); lineTo(7.4f, 20f); lineTo(16.6f, 20f); lineTo(17.5f, 6.5f)
        moveTo(10f, 10.5f); lineTo(10.3f, 16.5f)
        moveTo(14f, 10.5f); lineTo(13.7f, 16.5f)
    }

    val Edit: ImageVector = icon("Edit") {
        moveTo(4f, 20f); lineTo(5.2f, 15.6f); lineTo(16.4f, 4.4f)
        curveTo(17.2f, 3.6f, 18.5f, 3.6f, 19.3f, 4.4f)
        curveTo(20.1f, 5.2f, 20.1f, 6.5f, 19.3f, 7.3f)
        lineTo(8.1f, 18.5f)
        close()
        moveTo(14.8f, 6f); lineTo(18f, 9.2f)
    }

    val Share: ImageVector = icon("Share") {
        circle(6f, 12f, 2.8f)
        circle(17.5f, 5.5f, 2.8f)
        circle(17.5f, 18.5f, 2.8f)
        moveTo(8.5f, 10.7f); lineTo(15f, 6.8f)
        moveTo(8.5f, 13.3f); lineTo(15f, 17.2f)
    }

    val Export: ImageVector = icon("Export") {
        moveTo(12f, 15f); lineTo(12f, 3.5f)
        moveTo(7.5f, 7.5f); lineTo(12f, 3.5f); lineTo(16.5f, 7.5f)
        moveTo(4.5f, 14f); lineTo(4.5f, 19f)
        curveTo(4.5f, 20.1f, 5.4f, 21f, 6.5f, 21f)
        lineTo(17.5f, 21f)
        curveTo(18.6f, 21f, 19.5f, 20.1f, 19.5f, 19f)
        lineTo(19.5f, 14f)
    }

    val Import: ImageVector = icon("Import") {
        moveTo(12f, 3.5f); lineTo(12f, 15f)
        moveTo(7.5f, 10.5f); lineTo(12f, 15f); lineTo(16.5f, 10.5f)
        moveTo(4.5f, 14f); lineTo(4.5f, 19f)
        curveTo(4.5f, 20.1f, 5.4f, 21f, 6.5f, 21f)
        lineTo(17.5f, 21f)
        curveTo(18.6f, 21f, 19.5f, 20.1f, 19.5f, 19f)
        lineTo(19.5f, 14f)
    }

    val Copy: ImageVector = icon("Copy") {
        roundRect(9f, 9f, 11f, 11f, 2.5f)
        moveTo(15f, 9f); lineTo(15f, 6.5f)
        curveTo(15f, 5.1f, 13.9f, 4f, 12.5f, 4f)
        lineTo(6.5f, 4f)
        curveTo(5.1f, 4f, 4f, 5.1f, 4f, 6.5f)
        lineTo(4f, 12.5f)
        curveTo(4f, 13.9f, 5.1f, 15f, 6.5f, 15f)
        lineTo(9f, 15f)
    }

    val Filter: ImageVector = icon("Filter") {
        moveTo(4f, 5f); lineTo(20f, 5f); lineTo(14f, 12.5f)
        lineTo(14f, 19f); lineTo(10f, 20.5f); lineTo(10f, 12.5f)
        close()
    }

    /** Alça de arrastar (seis pontos) — reordenar questões (R2). */
    val DragHandle: ImageVector = icon("DragHandle") {
        circle(9f, 6f, 1.3f); circle(15f, 6f, 1.3f)
        circle(9f, 12f, 1.3f); circle(15f, 12f, 1.3f)
        circle(9f, 18f, 1.3f); circle(15f, 18f, 1.3f)
    }

    val ExpandMore: ImageVector = icon("ExpandMore") {
        moveTo(5f, 9f); lineTo(12f, 16f); lineTo(19f, 9f)
    }

    val ExpandLess: ImageVector = icon("ExpandLess") {
        moveTo(5f, 15f); lineTo(12f, 8f); lineTo(19f, 15f)
    }

    val ArrowUp: ImageVector = icon("ArrowUp") {
        moveTo(12f, 19f); lineTo(12f, 5f)
        moveTo(6f, 11f); lineTo(12f, 5f); lineTo(18f, 11f)
    }

    val ArrowDown: ImageVector = icon("ArrowDown") {
        moveTo(12f, 5f); lineTo(12f, 19f)
        moveTo(6f, 13f); lineTo(12f, 19f); lineTo(18f, 13f)
    }

    /** Olho — pré-visualização sempre a um toque (R2). */
    val Visibility: ImageVector = icon("Visibility") {
        moveTo(2.5f, 12f)
        curveTo(5.5f, 6.5f, 8.8f, 4.5f, 12f, 4.5f)
        curveTo(15.2f, 4.5f, 18.5f, 6.5f, 21.5f, 12f)
        curveTo(18.5f, 17.5f, 15.2f, 19.5f, 12f, 19.5f)
        curveTo(8.8f, 19.5f, 5.5f, 17.5f, 2.5f, 12f)
        close()
        circle(12f, 12f, 3.2f)
    }

    /** Impressora — saída impressa da prévia (R2). */
    val Print: ImageVector = icon("Print") {
        moveTo(7f, 8f); lineTo(7f, 3.5f); lineTo(17f, 3.5f); lineTo(17f, 8f)
        roundRect(3.5f, 8f, 17f, 8f, 2.5f)
        moveTo(7f, 13.5f); lineTo(7f, 20.5f); lineTo(17f, 20.5f); lineTo(17f, 13.5f)
        moveTo(17.8f, 11f); lineTo(17.9f, 11f)
    }

    /** Imagem (montanha e sol) — inserir imagem no texto (R2). */
    val Image: ImageVector = icon("Image") {
        roundRect(3.5f, 5f, 17f, 14f, 2.5f)
        circle(9f, 10f, 1.8f)
        moveTo(4.5f, 17.5f); lineTo(10f, 12.5f); lineTo(13.5f, 15.5f)
        lineTo(16f, 13.5f); lineTo(19.5f, 17f)
    }

    /** Sigma — equação (R2). */
    val Equation: ImageVector = icon("Equation") {
        moveTo(17.5f, 4.5f); lineTo(7f, 4.5f); lineTo(13.5f, 12f)
        lineTo(7f, 19.5f); lineTo(17.5f, 19.5f)
    }

    /** Lista com marcadores — formatação de lista (R2). */
    val FormatList: ImageVector = icon("FormatList") {
        circle(5f, 6f, 1.2f); circle(5f, 12f, 1.2f); circle(5f, 18f, 1.2f)
        moveTo(10f, 6f); lineTo(20f, 6f)
        moveTo(10f, 12f); lineTo(20f, 12f)
        moveTo(10f, 18f); lineTo(20f, 18f)
    }

    /** Citação — formatação de citação (R2). */
    val FormatQuote: ImageVector = icon("FormatQuote") {
        moveTo(5f, 7f); lineTo(5f, 17f)
        moveTo(10f, 8f); lineTo(19f, 8f)
        moveTo(10f, 12.5f); lineTo(19f, 12.5f)
        moveTo(10f, 17f); lineTo(16f, 17f)
    }

    /** Paleta — aba Aparência (R2). */
    val Palette: ImageVector = icon("Palette") {
        circle(12f, 12f, 8.5f)
        circle(8.5f, 10f, 1.3f)
        circle(12.5f, 7.8f, 1.3f)
        circle(16f, 11f, 1.3f)
        moveTo(12f, 20.5f)
        curveTo(11f, 18.5f, 12.5f, 16.8f, 14.5f, 16.8f)
        lineTo(17f, 16.8f)
    }

    /** Cartão com bolhas — aba Cartão-resposta (R2). */
    val AnswerCard: ImageVector = icon("AnswerCard") {
        roundRect(3.5f, 5f, 17f, 14f, 2.5f)
        circle(8f, 10f, 1.6f)
        moveTo(12f, 10f); lineTo(17f, 10f)
        circle(8f, 15f, 1.6f)
        moveTo(12f, 15f); lineTo(17f, 15f)
    }

    /** Prédio escolar com bandeira — selos de turma/escola. */
    val School: ImageVector = icon("School") {
        moveTo(12f, 3f); lineTo(12f, 7f)
        moveTo(12f, 3.4f); lineTo(15.5f, 4.6f); lineTo(12f, 5.8f)
        moveTo(4f, 21f); lineTo(4f, 10.5f); lineTo(12f, 7f); lineTo(20f, 10.5f)
        lineTo(20f, 21f)
        moveTo(3f, 21f); lineTo(21f, 21f)
        moveTo(10f, 21f); lineTo(10f, 15.5f); lineTo(14f, 15.5f); lineTo(14f, 21f)
    }
}
