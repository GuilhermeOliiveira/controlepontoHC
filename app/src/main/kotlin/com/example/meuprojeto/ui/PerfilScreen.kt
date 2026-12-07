package com.example.meuprojeto.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.meuprojeto.data.BrazilSpHolidays
import com.example.meuprojeto.data.CpfUtils
import com.example.meuprojeto.data.DefaultTimes
import com.example.meuprojeto.data.TimeUtils
import com.example.meuprojeto.data.UserProfile
import com.example.meuprojeto.ui.icons.PontoIcons
import com.example.meuprojeto.ui.theme.PontoDimens
import com.example.meuprojeto.ui.theme.PontoTheme
import com.example.meuprojeto.ui.theme.tabular

/**
 * Aba "Perfil": exibe e permite editar nome/CPF do usuário autenticado,
 * configurar jornada padrão, visualizar feriados BR/SP, sincronizar com Supabase e encerrar sessão.
 */
@Composable
fun PerfilTabContent(
    profile: UserProfile,
    pontoState: PontoUiState,
    onUpdateProfile: (fullName: String, cpf: String) -> Unit,
    onChangePassword: (newPassword: String, confirmPassword: String) -> Unit,
    onSaveDefaults: (DefaultTimes) -> Unit,
    onSyncNow: () -> Unit,
    onSignOut: () -> Unit
) {
    val extended = PontoTheme.colors
    var fullName by remember(profile) { mutableStateOf(profile.fullName) }
    var cpfDigits by remember(profile) { mutableStateOf(CpfUtils.digitsOnly(profile.cpf)) }
    var showDefaultsDialog by remember { mutableStateOf(false) }
    var showHolidaysDialog by remember { mutableStateOf(false) }
    var showChangePasswordDialog by remember { mutableStateOf(false) }
    var showSignOutConfirm by remember { mutableStateOf(false) }

    val formattedCpf = remember(cpfDigits) { CpfUtils.format(cpfDigits) }
    val cpfError = cpfDigits.isNotEmpty() && (cpfDigits.length < 11 || !CpfUtils.isValid(cpfDigits))
    val dailyTarget = TimeUtils.expectedDailyDuration(pontoState.defaults)
    val holidaysYear = pontoState.selectedMonth.year
    val yearHolidays = remember(holidaysYear) { BrazilSpHolidays.holidaysForYear(holidaysYear) }

    val heroGradient = Brush.linearGradient(
        colors = listOf(extended.heroGradientStart, extended.heroGradientMid, extended.heroGradientEnd)
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = PontoDimens.SpaceLg,
            end = PontoDimens.SpaceLg,
            top = PontoDimens.SpaceSm,
            bottom = PontoDimens.Space2xl
        ),
        verticalArrangement = Arrangement.spacedBy(PontoDimens.SpaceMd)
    ) {
        // Profile Header Card
        item(key = "profile_hero") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(PontoDimens.RadiusXl))
                    .background(heroGradient)
                    .border(1.dp, extended.heroGlassBorder, RoundedCornerShape(PontoDimens.RadiusXl))
                    .padding(PontoDimens.SpaceXl)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(extended.heroGlassSurface)
                            .border(2.dp, extended.heroGlassBorder, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = profile.initials,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = extended.onHero
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = profile.fullName.ifBlank { "Usuário ControlePontoHC" },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = extended.onHero
                        )
                        if (profile.email.isNotBlank()) {
                            Text(
                                text = profile.email,
                                style = MaterialTheme.typography.bodySmall,
                                color = extended.onHeroMuted
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = extended.heroGlassSurface,
                            border = BorderStroke(1.dp, extended.heroGlassBorder)
                        ) {
                            Text(
                                text = if (profile.provider.equals("google", ignoreCase = true)) {
                                    "Conta Google · Supabase"
                                } else {
                                    "E-mail e Senha · Supabase"
                                },
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = extended.onHero
                            )
                        }
                    }
                }
            }
        }

        // Personal Information Form Card
        item(key = "personal_info") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(PontoDimens.RadiusLg),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, extended.cardBorder)
            ) {
                Column(
                    modifier = Modifier.padding(PontoDimens.SpaceLg),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Dados cadastrais",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    OutlinedTextField(
                        value = fullName,
                        onValueChange = { fullName = it },
                        label = { Text("Nome completo") },
                        leadingIcon = {
                            Icon(PontoIcons.User, contentDescription = null, modifier = Modifier.size(18.dp))
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(PontoDimens.RadiusMd),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words)
                    )

                    OutlinedTextField(
                        value = formattedCpf,
                        onValueChange = { cpfDigits = CpfUtils.digitsOnly(it) },
                        label = { Text("CPF") },
                        placeholder = { Text("000.000.000-00") },
                        leadingIcon = {
                            Icon(PontoIcons.IdCard, contentDescription = null, modifier = Modifier.size(18.dp))
                        },
                        isError = cpfError,
                        supportingText = if (cpfError) {
                            { Text("Informe um CPF válido com 11 dígitos.") }
                        } else {
                            null
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(PontoDimens.RadiusMd),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )

                    Button(
                        onClick = { onUpdateProfile(fullName, cpfDigits) },
                        enabled = fullName.trim().length >= 3 && !cpfError,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(PontoDimens.RadiusMd)
                    ) {
                        Icon(PontoIcons.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Salvar dados do perfil")
                    }
                }
            }
        }

        // Work Rules & Holidays Card
        item(key = "work_rules") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(PontoDimens.RadiusLg),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, extended.cardBorder)
            ) {
                Column(
                    modifier = Modifier.padding(PontoDimens.SpaceLg),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Jornada e regras",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    RuleRow("Horário padrão", "${pontoState.defaults.entrada}–${pontoState.defaults.almocoInicio} / ${pontoState.defaults.almocoFim}–${pontoState.defaults.saida}")
                    RuleRow("Meta diária esperada", TimeUtils.formatDuration(dailyTarget))
                    RuleRow("Limite máximo diário", "10:00 (regra obrigatória)")
                    RuleRow("Feriados ativos ($holidaysYear)", "${yearHolidays.size} datas (Brasil + SP)")

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showDefaultsDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp),
                            shape = RoundedCornerShape(PontoDimens.RadiusMd)
                        ) {
                            Icon(PontoIcons.Sliders, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Horários")
                        }
                        OutlinedButton(
                            onClick = { showHolidaysDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp),
                            shape = RoundedCornerShape(PontoDimens.RadiusMd)
                        ) {
                            Icon(PontoIcons.Calendar, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Ver feriados")
                        }
                    }
                }
            }
        }

        // Sync & Logout Card
        item(key = "account_actions") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(PontoDimens.RadiusLg),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, extended.cardBorder)
            ) {
                Column(
                    modifier = Modifier.padding(PontoDimens.SpaceLg),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Conta e nuvem",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    OutlinedButton(
                        onClick = onSyncNow,
                        enabled = !pontoState.isSyncing,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(PontoDimens.RadiusMd)
                    ) {
                        if (pontoState.isSyncing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Sincronizando com Supabase…")
                        } else {
                            Icon(PontoIcons.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Sincronizar com Supabase")
                        }
                    }

                    OutlinedButton(
                        onClick = { showChangePasswordDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(PontoDimens.RadiusMd)
                    ) {
                        Icon(PontoIcons.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Alterar senha")
                    }

                    OutlinedButton(
                        onClick = { showSignOutConfirm = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(PontoDimens.RadiusMd),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f))
                    ) {
                        Icon(PontoIcons.LogOut, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Sair da conta")
                    }
                }
            }
        }
    }

    if (showDefaultsDialog) {
        DefaultsEditorDialog(
            initial = pontoState.defaults,
            onDismiss = { showDefaultsDialog = false },
            onSave = { newDefaults ->
                onSaveDefaults(newDefaults)
                showDefaultsDialog = false
            }
        )
    }

    if (showHolidaysDialog) {
        AlertDialog(
            onDismissRequest = { showHolidaysDialog = false },
            shape = RoundedCornerShape(PontoDimens.RadiusXl),
            title = { Text("Feriados Brasil / SP ($holidaysYear)") },
            text = {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(yearHolidays) { holiday ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = holiday.date.format(brDateFormatter),
                                    style = MaterialTheme.typography.labelLarge.tabular(),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = holiday.scope.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = holiday.name,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(top = 6.dp),
                                color = MaterialTheme.colorScheme.outlineVariant
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { showHolidaysDialog = false }) { Text("Fechar") }
            }
        )
    }

    if (showChangePasswordDialog) {
        var newPass by remember { mutableStateOf("") }
        var confirmPass by remember { mutableStateOf("") }
        val mismatch = confirmPass.isNotEmpty() && newPass != confirmPass
        AlertDialog(
            onDismissRequest = { showChangePasswordDialog = false },
            shape = RoundedCornerShape(PontoDimens.RadiusXl),
            title = { Text("Alterar senha") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = newPass,
                        onValueChange = { newPass = it },
                        label = { Text("Nova senha (mín. 6 caracteres)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(PontoDimens.RadiusMd),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                    )
                    OutlinedTextField(
                        value = confirmPass,
                        onValueChange = { confirmPass = it },
                        label = { Text("Confirmar nova senha") },
                        visualTransformation = PasswordVisualTransformation(),
                        isError = mismatch,
                        supportingText = if (mismatch) { { Text("As senhas não coincidem.") } } else null,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(PontoDimens.RadiusMd),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showChangePasswordDialog = false
                        onChangePassword(newPass, confirmPass)
                    },
                    enabled = newPass.length >= 6 && newPass == confirmPass
                ) {
                    Text("Atualizar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showChangePasswordDialog = false }) { Text("Cancelar") }
            }
        )
    }

    if (showSignOutConfirm) {
        AlertDialog(
            onDismissRequest = { showSignOutConfirm = false },
            shape = RoundedCornerShape(PontoDimens.RadiusXl),
            title = { Text("Sair da conta") },
            text = { Text("Tem certeza de que deseja encerrar sua sessão no ControlePontoHC?") },
            confirmButton = {
                Button(
                    onClick = {
                        showSignOutConfirm = false
                        onSignOut()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Sair")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutConfirm = false }) { Text("Cancelar") }
            }
        )
    }
}

@Composable
private fun RuleRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.tabular(),
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
