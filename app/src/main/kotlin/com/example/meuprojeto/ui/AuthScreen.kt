package com.example.meuprojeto.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.meuprojeto.data.CpfUtils
import com.example.meuprojeto.ui.icons.PontoIcons
import com.example.meuprojeto.ui.theme.PontoDimens
import com.example.meuprojeto.ui.theme.PontoTheme

private enum class AuthMode(val label: String) {
    LOGIN("Entrar"),
    SIGN_UP("Criar conta")
}

/**
 * Tela de autenticação completa seguindo UI/UX Pro Max (WCAG 2.2 AA Accessible Authentication):
 * suporta gerenciadores de senha, colar, Google OAuth, e-mail/senha e cadastro com validação real de CPF.
 */
@Composable
fun AuthScreen(
    state: AuthUiState,
    onSignInEmail: (email: String, password: String) -> Unit,
    onSignUpEmail: (fullName: String, cpf: String, email: String, password: String, confirmPassword: String) -> Unit,
    onSignInGoogle: () -> Unit,
    onResetPassword: (email: String) -> Unit,
    onResendConfirmation: (email: String) -> Unit,
    onVerifySignupCode: (email: String, code: String) -> Unit,
    onVerifyRecoveryCode: (email: String, code: String) -> Unit,
    onClearFeedback: () -> Unit
) {
    val extended = PontoTheme.colors
    val focusManager = LocalFocusManager.current

    var mode by rememberSaveable { mutableStateOf(AuthMode.LOGIN) }
    var fullName by rememberSaveable { mutableStateOf("") }
    var cpfDigits by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var confirmPassword by rememberSaveable { mutableStateOf("") }
    var showPassword by rememberSaveable { mutableStateOf(false) }
    var showConfirmPassword by rememberSaveable { mutableStateOf(false) }
    var showForgotPasswordDialog by remember { mutableStateOf(false) }
    var showSignupCodeDialog by remember { mutableStateOf(false) }

    val heroGradient = Brush.linearGradient(
        colors = listOf(
            extended.heroGradientStart,
            extended.heroGradientMid,
            extended.heroGradientEnd
        )
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .imePadding()
            .navigationBarsPadding()
    ) {
        // Branded Executive Hero Header
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(heroGradient)
                .statusBarsPadding()
                .padding(horizontal = PontoDimens.Space2xl, vertical = 32.dp)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(extended.heroGlassSurface)
                            .border(1.dp, extended.heroGlassBorder, RoundedCornerShape(14.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = PontoIcons.Clock,
                            contentDescription = null,
                            modifier = Modifier.size(26.dp),
                            tint = extended.onHero
                        )
                    }
                    Column {
                        Text(
                            text = "ControlePontoHC",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = extended.onHero
                        )
                        Text(
                            text = "Jornada, banco de horas e férias",
                            style = MaterialTheme.typography.bodySmall,
                            color = extended.onHeroMuted
                        )
                    }
                }

                Text(
                    text = if (mode == AuthMode.LOGIN) {
                        "Acesse sua conta para registrar o ponto e acompanhar seu saldo de horas."
                    } else {
                        "Crie sua conta para sincronizar seus registros, banco de horas e férias na nuvem."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = extended.onHero.copy(alpha = 0.92f)
                )
            }
        }

        // Main Auth Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = PontoDimens.SpaceXl, vertical = PontoDimens.SpaceXl),
            verticalArrangement = Arrangement.spacedBy(PontoDimens.SpaceLg)
        ) {
            // Segmented Mode Toggle (Entrar / Criar conta)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(PontoDimens.RadiusMd),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, extended.cardBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    AuthMode.entries.forEach { tab ->
                        val selected = tab == mode
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(enabled = !state.isSubmitting) {
                                    mode = tab
                                    onClearFeedback()
                                },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
                            shadowElevation = if (selected) 2.dp else 0.dp
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Inline Error / Info Feedback Banner
            state.errorMessage?.let { error ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(PontoDimens.RadiusMd),
                    color = MaterialTheme.colorScheme.errorContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = PontoIcons.AlertTriangle,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Text(
                            text = error,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            state.infoMessage?.let { info ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(PontoDimens.RadiusMd),
                    color = extended.successContainer,
                    border = BorderStroke(1.dp, extended.success.copy(alpha = 0.4f))
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = PontoIcons.CheckCircle,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                                tint = extended.onSuccessContainer
                            )
                            Text(
                                text = info,
                                style = MaterialTheme.typography.bodySmall,
                                color = extended.onSuccessContainer
                            )
                        }
                        state.pendingConfirmationEmail?.let { pendingEmail ->
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(
                                    onClick = { onResendConfirmation(pendingEmail) },
                                    enabled = !state.isSubmitting
                                ) {
                                    Text(
                                        text = "Reenviar e-mail",
                                        color = extended.onSuccessContainer,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                TextButton(
                                    onClick = { showSignupCodeDialog = true },
                                    enabled = !state.isSubmitting
                                ) {
                                    Text(
                                        text = "Digitar código",
                                        color = extended.onSuccessContainer,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (state.infoMessage == null && state.pendingConfirmationEmail != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onResendConfirmation(state.pendingConfirmationEmail) },
                        enabled = !state.isSubmitting,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(PontoDimens.RadiusMd)
                    ) {
                        Text("Reenviar e-mail")
                    }
                    Button(
                        onClick = { showSignupCodeDialog = true },
                        enabled = !state.isSubmitting,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(PontoDimens.RadiusMd)
                    ) {
                        Text("Digitar código")
                    }
                }
            }

            // Google Sign-In CTA
            OutlinedButton(
                onClick = onSignInGoogle,
                enabled = !state.isSubmitting,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(PontoDimens.RadiusMd),
                border = BorderStroke(1.dp, extended.cardBorder),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface
                )
            ) {
                Icon(
                    imageVector = PontoIcons.GoogleG,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = Color.Unspecified
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Continuar com conta Google",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                HorizontalDivider(modifier = Modifier.weight(1f), color = extended.cardBorder)
                Text(
                    text = "ou com e-mail e senha",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                HorizontalDivider(modifier = Modifier.weight(1f), color = extended.cardBorder)
            }

            // Form Content
            AnimatedContent(
                targetState = mode,
                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(150)) },
                label = "authFormMode"
            ) { currentMode ->
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    if (currentMode == AuthMode.LOGIN) {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.CenterEnd
                        ) {
                            TextButton(
                                onClick = {
                                    onClearFeedback()
                                    showForgotPasswordDialog = true
                                },
                                enabled = !state.isSubmitting
                            ) {
                                Text(
                                    text = "Esqueci minha senha",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    if (currentMode == AuthMode.SIGN_UP) {
                        OutlinedTextField(
                            value = fullName,
                            onValueChange = {
                                fullName = it
                                onClearFeedback()
                            },
                            label = { Text("Nome completo") },
                            placeholder = { Text("Ex.: Maria Silva Santos") },
                            leadingIcon = {
                                Icon(
                                    imageVector = PontoIcons.User,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                            },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(PontoDimens.RadiusMd),
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Words,
                                imeAction = ImeAction.Next
                            ),
                            keyboardActions = KeyboardActions(
                                onNext = { focusManager.moveFocus(FocusDirection.Down) }
                            )
                        )

                        val formattedCpf = remember(cpfDigits) { CpfUtils.format(cpfDigits) }
                        val cpfComplete = cpfDigits.length == 11
                        val cpfValid = remember(cpfDigits) { CpfUtils.isValid(cpfDigits) }

                        OutlinedTextField(
                            value = formattedCpf,
                            onValueChange = { input ->
                                cpfDigits = CpfUtils.digitsOnly(input)
                                onClearFeedback()
                            },
                            label = { Text("CPF") },
                            placeholder = { Text("000.000.000-00") },
                            leadingIcon = {
                                Icon(
                                    imageVector = PontoIcons.IdCard,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                            },
                            trailingIcon = if (cpfComplete) {
                                {
                                    Icon(
                                        imageVector = if (cpfValid) PontoIcons.CheckCircle else PontoIcons.AlertTriangle,
                                        contentDescription = if (cpfValid) "CPF válido" else "CPF inválido",
                                        modifier = Modifier.size(20.dp),
                                        tint = if (cpfValid) extended.success else MaterialTheme.colorScheme.error
                                    )
                                }
                            } else {
                                null
                            },
                            isError = cpfComplete && !cpfValid,
                            supportingText = if (cpfComplete && !cpfValid) {
                                { Text("CPF inválido. Confira os dígitos informados.") }
                            } else {
                                null
                            },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(PontoDimens.RadiusMd),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number,
                                imeAction = ImeAction.Next
                            ),
                            keyboardActions = KeyboardActions(
                                onNext = { focusManager.moveFocus(FocusDirection.Down) }
                            )
                        )
                    }

                    OutlinedTextField(
                        value = email,
                        onValueChange = {
                            email = it
                            onClearFeedback()
                        },
                        label = { Text("E-mail") },
                        placeholder = { Text("seu.email@exemplo.com") },
                        leadingIcon = {
                            Icon(
                                imageVector = PontoIcons.Mail,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(PontoDimens.RadiusMd),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Email,
                            imeAction = ImeAction.Next
                        ),
                        keyboardActions = KeyboardActions(
                            onNext = { focusManager.moveFocus(FocusDirection.Down) }
                        )
                    )

                    OutlinedTextField(
                        value = password,
                        onValueChange = {
                            password = it
                            onClearFeedback()
                        },
                        label = { Text("Senha") },
                        placeholder = { Text("Mínimo 6 caracteres") },
                        leadingIcon = {
                            Icon(
                                imageVector = PontoIcons.Lock,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        trailingIcon = {
                            IconButton(
                                onClick = { showPassword = !showPassword },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = if (showPassword) PontoIcons.EyeOff else PontoIcons.Eye,
                                    contentDescription = if (showPassword) "Ocultar senha" else "Mostrar senha",
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        },
                        visualTransformation = if (showPassword) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(PontoDimens.RadiusMd),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = if (currentMode == AuthMode.LOGIN) ImeAction.Done else ImeAction.Next
                        ),
                        keyboardActions = KeyboardActions(
                            onNext = { focusManager.moveFocus(FocusDirection.Down) },
                            onDone = {
                                focusManager.clearFocus()
                                onSignInEmail(email, password)
                            }
                        )
                    )

                    if (currentMode == AuthMode.LOGIN) {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.CenterEnd
                        ) {
                            TextButton(
                                onClick = {
                                    onClearFeedback()
                                    showForgotPasswordDialog = true
                                },
                                enabled = !state.isSubmitting
                            ) {
                                Text(
                                    text = "Esqueci minha senha",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    if (currentMode == AuthMode.SIGN_UP) {
                        val passwordsMismatch = confirmPassword.isNotEmpty() && confirmPassword != password
                        OutlinedTextField(
                            value = confirmPassword,
                            onValueChange = {
                                confirmPassword = it
                                onClearFeedback()
                            },
                            label = { Text("Confirmar senha") },
                            placeholder = { Text("Repita sua senha") },
                            leadingIcon = {
                                Icon(
                                    imageVector = PontoIcons.Lock,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                            },
                            trailingIcon = {
                                IconButton(
                                    onClick = { showConfirmPassword = !showConfirmPassword },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = if (showConfirmPassword) PontoIcons.EyeOff else PontoIcons.Eye,
                                        contentDescription = if (showConfirmPassword) {
                                            "Ocultar confirmação de senha"
                                        } else {
                                            "Mostrar confirmação de senha"
                                        },
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            },
                            visualTransformation = if (showConfirmPassword) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            isError = passwordsMismatch,
                            supportingText = if (passwordsMismatch) {
                                { Text("As senhas não coincidem.") }
                            } else {
                                null
                            },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(PontoDimens.RadiusMd),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    focusManager.clearFocus()
                                    onSignUpEmail(fullName, cpfDigits, email, password, confirmPassword)
                                }
                            )
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    Button(
                        onClick = {
                            focusManager.clearFocus()
                            if (currentMode == AuthMode.LOGIN) {
                                onSignInEmail(email, password)
                            } else {
                                onSignUpEmail(fullName, cpfDigits, email, password, confirmPassword)
                            }
                        },
                        enabled = !state.isSubmitting,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp),
                        shape = RoundedCornerShape(PontoDimens.RadiusMd),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = extended.accentCta,
                            contentColor = extended.onAccentCta
                        )
                    ) {
                        if (state.isSubmitting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.5.dp,
                                color = extended.onAccentCta
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Processando…",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        } else {
                            Icon(
                                imageVector = PontoIcons.LogIn,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (currentMode == AuthMode.LOGIN) "Entrar na conta" else "Criar minha conta",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            Text(
                text = "Seus dados ficam protegidos com autenticação Supabase e sincronizados de forma segura.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
            )
        }
    }

    if (showForgotPasswordDialog) {
        var resetEmail by remember(email) { mutableStateOf(email) }
        var hasRecoveryCode by remember { mutableStateOf(false) }
        var recoveryCode by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showForgotPasswordDialog = false },
            shape = RoundedCornerShape(PontoDimens.RadiusXl),
            icon = {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = PontoIcons.Lock,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            },
            title = { Text("Recuperar senha") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = if (hasRecoveryCode) {
                            "Digite seu e-mail e o código numérico enviado para redefinir sua senha."
                        } else {
                            "Informe o e-mail da sua conta para receber o link ou código de redefinição."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = resetEmail,
                        onValueChange = { resetEmail = it },
                        label = { Text("E-mail") },
                        placeholder = { Text("seu.email@exemplo.com") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(PontoDimens.RadiusMd),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email)
                    )
                    if (hasRecoveryCode) {
                        OutlinedTextField(
                            value = recoveryCode,
                            onValueChange = { recoveryCode = it.filter { ch -> ch.isDigit() }.take(8) },
                            label = { Text("Código do e-mail") },
                            placeholder = { Text("Ex.: 123456") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(PontoDimens.RadiusMd),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                    }
                    TextButton(
                        onClick = { hasRecoveryCode = !hasRecoveryCode }
                    ) {
                        Text(
                            if (hasRecoveryCode) "Enviar novo link por e-mail" else "Já tenho um código"
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showForgotPasswordDialog = false
                        if (hasRecoveryCode) {
                            onVerifyRecoveryCode(resetEmail, recoveryCode)
                        } else {
                            onResetPassword(resetEmail)
                        }
                    },
                    enabled = resetEmail.trim().contains("@") &&
                        (!hasRecoveryCode || recoveryCode.trim().length >= 6),
                    shape = RoundedCornerShape(PontoDimens.RadiusSm)
                ) {
                    Text(if (hasRecoveryCode) "Validar código" else "Enviar link")
                }
            },
            dismissButton = {
                TextButton(onClick = { showForgotPasswordDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    if (showSignupCodeDialog) {
        var confirmEmail by remember(state.pendingConfirmationEmail, email) {
            mutableStateOf(state.pendingConfirmationEmail ?: email)
        }
        var signupCode by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showSignupCodeDialog = false },
            shape = RoundedCornerShape(PontoDimens.RadiusXl),
            icon = {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = PontoIcons.Mail,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            },
            title = { Text("Confirmar e-mail com código") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Digite o código numérico enviado para o seu e-mail para ativar sua conta.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = confirmEmail,
                        onValueChange = { confirmEmail = it },
                        label = { Text("E-mail") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(PontoDimens.RadiusMd),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email)
                    )
                    OutlinedTextField(
                        value = signupCode,
                        onValueChange = { signupCode = it.filter { ch -> ch.isDigit() }.take(8) },
                        label = { Text("Código de confirmação") },
                        placeholder = { Text("Ex.: 123456") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(PontoDimens.RadiusMd),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSignupCodeDialog = false
                        onVerifySignupCode(confirmEmail, signupCode)
                    },
                    enabled = confirmEmail.trim().contains("@") && signupCode.trim().length >= 6,
                    shape = RoundedCornerShape(PontoDimens.RadiusSm)
                ) {
                    Text("Confirmar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignupCodeDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }
}
