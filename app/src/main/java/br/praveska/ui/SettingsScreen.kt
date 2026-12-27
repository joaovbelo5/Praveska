package br.praveska.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import br.praveska.data.Repository
import br.praveska.model.AppSettings
import br.praveska.model.Backup
import br.praveska.model.BackupData
import br.praveska.model.ColorSchemeGen
import br.praveska.model.HelpContent
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Versão exibida na tela Sobre (manter em sincronia com o build.gradle). */
const val APP_VERSION = "0.7.0"

private fun formatDateTime(epochMs: Long): String =
    if (epochMs <= 0) "nunca"
    else SimpleDateFormat("dd/MM/yyyy 'às' HH:mm", Locale("pt", "BR")).format(Date(epochMs))

private fun backupFileName(now: Long = System.currentTimeMillis()): String {
    val stamp = SimpleDateFormat("yyyy-MM-dd-HHmm", Locale.US).format(Date(now))
    return "Praveska-backup-$stamp.${Backup.EXTENSION}"
}

/**
 * Ajustes (Fase 4): tema, backup/restauração completos, lembrete de
 * backup, primeiro uso guiado, ajuda embutida e sobre. Nada que já
 * existia foi escondido para cá — é só o que é do app inteiro.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    repository: Repository,
    settings: AppSettings,
    onSettingsChange: (AppSettings) -> Unit,
    onRestored: (AppSettings) -> Unit,
    onShowOnboarding: () -> Unit,
) {
    val context = LocalContext.current
    var pendingSaveBytes by remember { mutableStateOf<ByteArray?>(null) }
    var pendingRestore by remember { mutableStateOf<BackupData?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun toast(message: String) {
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
    }

    fun post(block: () -> Unit) {
        android.os.Handler(android.os.Looper.getMainLooper()).post(block)
    }

    val saveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        val bytes = pendingSaveBytes
        pendingSaveBytes = null
        if (uri != null && bytes != null) {
            Thread {
                val ok = try {
                    context.contentResolver.openOutputStream(uri, "wt")?.use {
                        it.write(bytes)
                    } != null
                } catch (t: Throwable) {
                    false
                }
                post {
                    busy = false
                    if (ok) {
                        onSettingsChange(
                            br.praveska.model.BackupReminder.markBackedUp(settings),
                        )
                        toast("Backup salvo. Guarde esse arquivo num lugar seguro.")
                    } else {
                        toast("Não consegui salvar o backup. Tente de novo.")
                    }
                }
            }.start()
        } else {
            busy = false
        }
    }

    val restoreLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            busy = true
            Thread {
                val result: Any = try {
                    val bytes = context.contentResolver.openInputStream(uri)
                        ?.use { it.readBytes() }
                        ?: throw Backup.BackupException("Não consegui ler esse arquivo.")
                    repository.parseBackup(bytes)
                } catch (e: Backup.BackupException) {
                    e
                } catch (t: Throwable) {
                    Backup.BackupException(
                        "Não consegui ler esse arquivo. Confira se é um backup " +
                            ".${Backup.EXTENSION} do Praveska.",
                    )
                }
                post {
                    busy = false
                    when (result) {
                        is BackupData -> pendingRestore = result
                        is Backup.BackupException -> toast(result.message ?: "Arquivo inválido.")
                    }
                }
            }.start()
        }
    }

    fun makeBackup(share: Boolean) {
        if (busy) return
        busy = true
        Thread {
            val bytes = try {
                repository.exportBackupBytes(settings, APP_VERSION)
            } catch (t: Throwable) {
                null
            }
            post {
                if (bytes == null) {
                    busy = false
                    toast("Não consegui gerar o backup. Tente de novo.")
                } else if (share) {
                    busy = false
                    if (shareBytesFile(
                            context, bytes, backupFileName(),
                            chooserTitle = "Compartilhar backup do Praveska",
                        )
                    ) {
                        onSettingsChange(
                            br.praveska.model.BackupReminder.markBackedUp(settings),
                        )
                    } else {
                        toast("Não consegui abrir o compartilhamento.")
                    }
                } else {
                    pendingSaveBytes = bytes
                    try {
                        saveLauncher.launch(backupFileName())
                    } catch (t: Throwable) {
                        pendingSaveBytes = null
                        busy = false
                        toast("Não consegui abrir o seletor de destino.")
                    }
                }
            }
        }.start()
    }

    Column(
        modifier = Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
    ) {
        Text(
            "Ajustes",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.primary,
        )

        SectionTitle("Tema do app")
        Text(
            "Claro, escuro ou seguindo o aparelho. Não muda o visual da prova impressa.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        ChoiceChips(
            options = listOf(
                "system" to "Seguir o aparelho",
                "light" to "Claro",
                "dark" to "Escuro",
            ),
            selected = settings.theme,
            onSelect = { onSettingsChange(settings.copy(theme = it)) },
        )

        SectionTitle("Cor do app")
        Text(
            "A cor da marca é o padrão. Você pode usar as cores do " +
                "aparelho ou escolher uma cor sua — o app gera o esquema " +
                "inteiro com contraste garantido, no claro e no escuro. " +
                "Não muda o visual da prova impressa.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        ChoiceChips(
            options = listOf(
                "brand" to "Cor da marca",
                "device" to "Cores do aparelho",
                "custom" to "Cor personalizada",
            ),
            selected = settings.colorSource,
            onSelect = { onSettingsChange(settings.copy(colorSource = it)) },
        )
        if (settings.colorSource == "device" && Build.VERSION.SDK_INT < 31) {
            Spacer(Modifier.height(6.dp))
            Text(
                "As cores do aparelho precisam do Android 12 ou mais " +
                    "novo. Neste aparelho, o app usa a cor da marca " +
                    "enquanto essa opção estiver escolhida.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (settings.colorSource == "custom") {
            Spacer(Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ColorSchemeGen.CUSTOM_SAMPLES.forEach { (name, seed) ->
                    ColorSwatch(
                        name = name,
                        seedArgb = seed,
                        selected = settings.customSeed == seed,
                        onClick = {
                            onSettingsChange(settings.copy(customSeed = seed))
                        },
                    )
                }
            }
            if (settings.customSeed == 0) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "Escolha uma cor acima. Enquanto nenhuma estiver " +
                        "escolhida, o app usa a cor da marca.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        SectionTitle("Backup e restauração")
        Text(
            "Um arquivo único (.${Backup.EXTENSION}) com tudo: avaliações, banco " +
                "de questões, modelos, fontes importadas, imagens, turmas, " +
                "resultados e configurações. É assim que você troca de celular " +
                "sem perder nada. Guarde o arquivo fora do aparelho.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "Último backup: ${formatDateTime(settings.lastBackupAt)}",
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { makeBackup(share = false) },
                enabled = !busy,
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text("Fazer backup") }
            OutlinedButton(
                onClick = { makeBackup(share = true) },
                enabled = !busy,
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text("Compartilhar") }
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = {
                try {
                    restoreLauncher.launch(arrayOf("*/*"))
                } catch (t: Throwable) {
                    toast("Não consegui abrir o seletor de arquivos.")
                }
            },
            enabled = !busy,
            modifier = Modifier.heightIn(min = 48.dp),
        ) { Text("Restaurar de um backup…") }
        Text(
            "Restaurar substitui todos os dados atuais pelos do arquivo. " +
                "Antes, o app mostra o resumo do backup e pede confirmação.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        SectionTitle("Lembrete de backup")
        Text(
            "Aviso dentro do app quando passar do prazo desde o último backup. " +
                "Sem notificação e sem permissão nova.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        ChoiceChips(
            options = listOf(
                "weekly" to "Semanal",
                "monthly" to "Mensal",
                "off" to "Desligado",
            ),
            selected = settings.backupReminder,
            onSelect = {
                onSettingsChange(
                    settings.copy(backupReminder = it, backupSnoozedUntil = 0L),
                )
            },
        )

        SectionTitle("Ajuda e primeiro uso")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = onShowOnboarding,
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text("Ver o primeiro uso guiado") }
        }
        Spacer(Modifier.height(8.dp))
        HelpSection()

        SectionTitle("Sobre")
        Text(
            "Praveska $APP_VERSION — avaliações escolares em PDF estilo ENEM, " +
                "com correção pela câmera. Tudo fica salvo neste aparelho, sem " +
                "conta e sem internet. A câmera é a única permissão sensível, " +
                "pedida só ao abrir o scanner.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(24.dp))
    }

    pendingRestore?.let { data ->
        AlertDialog(
            onDismissRequest = { if (!busy) pendingRestore = null },
            title = { Text("Restaurar este backup?") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        "Backup de ${formatDateTime(data.exportedAt)}" +
                            if (data.appVersion.isNotBlank()) {
                                " (Praveska ${data.appVersion})"
                            } else {
                                ""
                            } + ", contendo:",
                    )
                    Spacer(Modifier.height(6.dp))
                    data.summaryLines().forEach { Text("• $it") }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Restaurar SUBSTITUI todos os dados atuais deste aparelho " +
                            "pelos do backup. Se quiser guardar o estado atual, " +
                            "faça um backup antes.",
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = !busy,
                    onClick = {
                        busy = true
                        Thread {
                            val restored = try {
                                repository.restoreBackup(data)
                            } catch (t: Throwable) {
                                null
                            }
                            post {
                                busy = false
                                pendingRestore = null
                                if (restored != null) {
                                    onRestored(restored)
                                    toast("Backup restaurado.")
                                } else {
                                    toast(
                                        "Não consegui restaurar. " +
                                            "Seus dados atuais não foram apagados de propósito; " +
                                            "tente de novo.",
                                    )
                                }
                            }
                        }.start()
                    },
                ) { Text("Substituir e restaurar") }
            },
            dismissButton = {
                TextButton(
                    enabled = !busy,
                    onClick = { pendingRestore = null },
                ) { Text("Cancelar") }
            },
        )
    }
}

/** Ajuda embutida pesquisável, com os tópicos em cartões expansíveis. */
@Composable
fun HelpSection() {
    var query by remember { mutableStateOf("") }
    var expandedId by remember { mutableStateOf<String?>(null) }
    val topics = remember(query) { HelpContent.search(query) }
    OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        label = { Text("Buscar na ajuda") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(8.dp))
    if (topics.isEmpty()) {
        Text(
            "Nada na ajuda para \"$query\". Tente outra palavra, como " +
                "\"cartão\", \"backup\" ou \"equação\".",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
    topics.forEach { topic ->
        val expanded = expandedId == topic.id
        Card(
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface,
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        topic.title,
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f).padding(top = 12.dp),
                    )
                    TextButton(
                        onClick = { expandedId = if (expanded) null else topic.id },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text(if (expanded) "Fechar" else "Abrir") }
                }
                if (expanded) {
                    Text(topic.body, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

/**
 * Primeiro uso guiado: boas-vindas curtas, puláveis, explicando o ciclo e
 * onde ficam os dados, com atalhos para o exemplo e para a primeira prova.
 */
@Composable
fun OnboardingDialog(
    onDismiss: () -> Unit,
    onOpenExample: () -> Unit,
    onCreateFirst: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Bem-vindo ao Praveska") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "O Praveska monta avaliações escolares em PDF estilo ENEM e " +
                        "corrige os cartões-resposta com a câmera do celular.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(10.dp))
                listOf(
                    "1. Crie a avaliação" to
                        "Múltipla escolha, verdadeiro ou falso, discursiva e redação, " +
                        "com equações e imagens. Personalize tudo por modelos.",
                    "2. Gere o PDF e imprima" to
                        "Capa, caderno, versões embaralhadas A–D e folha de gabarito, " +
                        "em um ou dois cartões por folha. Imprima em 100%, sem " +
                        "\"ajustar à página\".",
                    "3. Corrija pela câmera" to
                        "Aponte para cada cartão preenchido; o app lê, você confere " +
                        "na revisão e as notas saem calculadas, com relatórios e " +
                        "planilha.",
                    "Seus dados ficam só aqui" to
                        "Sem conta e sem internet. Para trocar de celular, faça " +
                        "backup por arquivo em Mais › Ajustes — o app lembra você.",
                ).forEach { (title, body) ->
                    Text(title, style = MaterialTheme.typography.titleSmall)
                    Text(
                        body,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                }
                Text(
                    "Já deixamos uma avaliação de exemplo editável e uma turma de " +
                        "exemplo para você ver tudo funcionando. A ajuda completa " +
                        "fica em Mais › Ajuda.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        },
        confirmButton = {
            Button(onClick = onCreateFirst) { Text("Criar minha primeira avaliação") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onOpenExample) { Text("Ver o exemplo") }
                TextButton(onClick = onDismiss) { Text("Pular") }
            }
        },
    )
}

/** Aviso de backup vencido, discreto, com ação direta e adiar. */
@Composable
fun BackupReminderBanner(
    lastBackupAt: Long,
    onBackupNow: () -> Unit,
    onSnooze: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = PraveskaShapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
        ),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                "Hora de fazer backup",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Text(
                if (lastBackupAt > 0) {
                    "Seu último backup foi em ${formatDateTime(lastBackupAt)}. " +
                        "Um arquivo novo protege avaliações, turmas e notas se " +
                        "você trocar ou perder o celular."
                } else {
                    "Você ainda não fez backup. Um arquivo protege avaliações, " +
                        "turmas e notas se você trocar ou perder o celular."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onBackupNow,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text("Fazer backup agora") }
                TextButton(
                    onClick = onSnooze,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text("Adiar 3 dias") }
            }
        }
    }
}
