package com.telegramyou.app.ui.profile

import com.telegramyou.app.i18n.tr

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TwoRowsTopAppBar
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity

import com.telegramyou.app.ui.components.withoutBottom
import com.telegramyou.app.ui.icons.Symbols
import com.telegramyou.app.ui.auth.PhoneEntry
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import com.telegramyou.app.ui.glass.GlassDropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.telegramyou.app.telegram.model.TelegramUser
import com.telegramyou.app.ui.auth.QrCode
import com.telegramyou.app.ui.common.rememberTextCopier
import com.telegramyou.app.ui.components.AvatarBubble
import com.telegramyou.app.ui.home.ProfileUiState
import com.telegramyou.app.ui.settings.IconTone
import com.telegramyou.app.ui.settings.SettingsGroup
import com.telegramyou.app.ui.settings.SettingsIcon
import com.telegramyou.app.ui.settings.settingsBackground

/**
 * The account this app is signed in as, as the official client shows it:
 * the photo large with the name and status under it, the three things done
 * from here as one Expressive [ButtonGroup] — a new photo, editing, Settings
 * — and what people can find you by as a segmented list. A QR code to share
 * the profile is in the corner, and the less common actions are in the
 * overflow menu.
 *
 * Editing is a full-screen dialog behind Edit rather than the fields on the
 * page itself, which is what this used to be: a profile that is a form reads
 * as a settings screen, not as you.
 *
 * Nothing here decides what is valid or whether saving is worth offering —
 * that lives in `:core` with tests, and arrives as [ProfileUiState].
 *
 * Content rather than a screen of its own, because it is a tab inside Home.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ProfileContent(
    me: TelegramUser?,
    profile: ProfileUiState,
    onDraftChange: (ProfileDraft) -> Unit,
    onSave: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onPhotoPicked: (String) -> Unit = {},
    onOpenSettings: () -> Unit = {},
    /** The accounts on this phone (2.3); null where there is no switching. */
    accounts: com.telegramyou.app.telegram.accounts.Accounts? = null,
    onSwitchAccount: (Int) -> Unit = {},
    onAddAccount: () -> Unit = {},
    /** The birthday, the profile colour and the emoji status; see ProfileLooksActions. */
    looks: ProfileLooksActions = ProfileLooksActions()
) {
    if (me == null) {
        // Before the client has answered. Not an error and not an empty
        // state: the account is on its way.
        Box(modifier.fillMaxSize().padding(contentPadding), contentAlignment = Alignment.Center) {
            Text(tr("Loading your account…", "Загружаем аккаунт…"))
        }
        return
    }
    var editing by rememberSaveable { mutableStateOf(false) }
    var editingBirthday by rememberSaveable { mutableStateOf(false) }
    var choosingColor by rememberSaveable { mutableStateOf(false) }
    var choosingStatus by rememberSaveable { mutableStateOf(false) }
    // What a non-Premium account tapped that Telegram keeps for Premium.
    var premiumFor by rememberSaveable { mutableStateOf<String?>(null) }
    var showingQr by rememberSaveable { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    val copy = rememberTextCopier()
    val link = me.username?.takeIf { it.isNotBlank() }?.let { "https://t.me/$it" }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { onPhotoPicked(it.toString()) }
    }
    val pickPhoto: () -> Unit = {
        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    // A save that went through closes the editor; the snackbar says so.
    LaunchedEffect(profile.savedCount) {
        if (profile.savedCount > 0) editing = false
    }
    if (editing) {
        ProfileEditor(
            profile = profile,
            onDraftChange = onDraftChange,
            onSave = onSave,
            onDismiss = { editing = false }
        )
    }
    if (editingBirthday) {
        BirthdayDialog(
            current = me.birthdate,
            onSave = { birthdate ->
                editingBirthday = false
                looks.onBirthdateChange(birthdate)
            },
            onDismiss = { editingBirthday = false }
        )
    }
    if (choosingColor) {
        ProfileColorDialog(
            current = me.profileColor,
            choices = looks.colorChoices,
            onPick = { id ->
                choosingColor = false
                looks.onProfileColorChange(id)
            },
            onDismiss = { choosingColor = false }
        )
    }
    if (choosingStatus) {
        EmojiStatusDialog(
            currentId = me.emojiStatusId,
            choices = looks.statusChoices,
            onPick = { id ->
                choosingStatus = false
                looks.onEmojiStatusChange(id)
            },
            onDismiss = { choosingStatus = false }
        )
    }
    premiumFor?.let { what -> PremiumNeededDialog(what) { premiumFor = null } }
    if (showingQr) {
        ProfileQr(
            me = me,
            link = link,
            onSetUsername = {
                showingQr = false
                editing = true
            },
            onDismiss = { showingQr = false }
        )
    }

    val collapse = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val type = MaterialTheme.typography
    // Reserve two name lines at the actual font scale, including large text.
    val headerTextHeight = with(LocalDensity.current) {
        (type.headlineMedium.lineHeight * 2).toDp() + type.bodyLarge.lineHeight.toDp()
    }
    Column(
        modifier = modifier.fillMaxSize()
            .padding(contentPadding.withoutBottom())
            .consumeWindowInsets(contentPadding.withoutBottom())
            .nestedScroll(collapse.nestedScrollConnection)
    ) {
        TwoRowsTopAppBar(
            windowInsets = WindowInsets(0),
            expandedHeight = 224.dp + headerTextHeight + if (me.profileColor != null) 40.dp else 0.dp,
            title = { expanded ->
                if (expanded) {
                    ProfileIdentityHeader(me, pickPhoto)
                } else {
                    com.telegramyou.app.ui.people.NameWithStatus(
                        name = me.displayName, emojiStatusId = me.emojiStatusId,
                        style = type.titleLarge, statusSize = 24.dp, maxLines = 1
                    )
                }
            },
            navigationIcon = {
                IconButton(onClick = { showingQr = true }) {
                    Icon(Symbols.QrCode2, contentDescription = tr("QR code", "QR-код"))
                }
            },
            actions = {
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Symbols.MoreVert, contentDescription = tr("More", "Ещё"))
                }
                GlassDropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text(if (link == null) tr("Set a username", "Задать имя пользователя") else tr("Change username", "Сменить имя пользователя")) },
                        leadingIcon = { Icon(Symbols.AlternateEmail, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            editing = true
                        }
                    )
                    if (link != null) {
                        DropdownMenuItem(
                            text = { Text(tr("Copy link to profile", "Скопировать ссылку на профиль")) },
                            leadingIcon = { Icon(Symbols.Link, contentDescription = null) },
                            onClick = {
                                menuOpen = false
                                copy(link)
                            }
                        )
                    }
                }
            }
            },
            scrollBehavior = collapse
        )
        Column(
            Modifier.fillMaxWidth().weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp + contentPadding.calculateBottomPadding())
        ) {
        Spacer(Modifier.height(20.dp))

        // Three actions that belong together — an Expressive ButtonGroup,
        // where the button under the finger widens and its neighbours give
        // way. Every item carries weight 1: without it the group sizes
        // each button to its label, three labelled buttons overflow a phone,
        // and the alpha's overflow path (ButtonGroup.kt:712) builds
        // constraints narrower than fillMaxWidth's minimum and throws. With
        // weights the row is divided, everything fits, and that path is
        // never taken. See ROADMAP, "ButtonGroup".
        val actions = listOf(
            Triple(tr("Set photo", "Фото"), Symbols.AddAPhoto, pickPhoto),
            Triple(tr("Edit", "Изменить"), Symbols.Edit, { editing = true }),
            Triple(tr("Settings", "Настройки"), Symbols.Settings, onOpenSettings)
        )
        ButtonGroup(
            overflowIndicator = { menuState -> ButtonGroupDefaults.OverflowIndicator(menuState = menuState) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
        ) {
            actions.forEach { (label, icon, onClick) ->
                customItem(
                    buttonGroupContent = {
                        val source = remember { MutableInteractionSource() }
                        ProfileAction(
                            label = label,
                            icon = icon,
                            onClick = onClick,
                            interactionSource = source,
                            modifier = Modifier.weight(1f).animateWidth(source)
                        )
                    },
                    // Only if the row ever cannot fit them; with the weights
                    // above it always can.
                    menuContent = {
                        DropdownMenuItem(
                            text = { Text(label) },
                            leadingIcon = { Icon(icon, contentDescription = null) },
                            onClick = onClick
                        )
                    }
                )
            }
        }

        // What people find you by, the value first and what it is under it,
        // as the official client and Android's contact card both put it.
        SettingsGroup {
            me.phoneNumber?.takeIf { it.isNotBlank() }?.let { phone ->
                item(
                        // Grouped as the country writes it — "+7 912 345-67-89"
                        // — with libphonenumber, the formatter the login
                        // screen types through; TDLib sends bare digits.
                        title = PhoneEntry.format(phone),
                        summary = tr("Mobile", "Мобильный"),
                        leading = { SettingsIcon(Symbols.Phone) },
                        onClick = { copy(phone) }
                    )
            }
            item(
                    title = me.username?.takeIf { it.isNotBlank() }?.let { "@$it" } ?: tr("No username", "Нет имени пользователя"),
                    summary = if (link != null) tr("Username · tap to copy the link", "Имя пользователя · нажмите, чтобы скопировать ссылку") else tr("Username · set one so people can find you", "Имя пользователя · задайте, чтобы вас находили"),
                    leading = { SettingsIcon(Symbols.AlternateEmail) },
                    onClick = { if (link != null) copy(link) else editing = true }
                )
            item(
                    title = me.bio.ifBlank { tr("Add a few words about yourself", "Расскажите немного о себе") },
                    summary = tr("Bio", "О себе"),
                    leading = { SettingsIcon(Symbols.Info) },
                    onClick = { editing = true }
                )
            item(
                    title = me.birthdate?.line(java.time.LocalDate.now()) ?: tr("Add your birthday", "Добавьте день рождения"),
                    summary = tr("Birthday", "День рождения"),
                    leading = { SettingsIcon(Symbols.Cake) },
                    onClick = { editingBirthday = true }
                )
        }
        // How the profile looks to others, which Telegram keeps for Premium.
        SettingsGroup {
            item(
                    title = tr("Profile colour", "Цвет профиля"),
                    summary = if (me.isPremium) {
                        if (me.profileColor != null) tr("Your profile's card", "Карточка вашего профиля") else tr("None", "Нет")
                    } else {
                        tr("Telegram Premium", "Telegram Premium")
                    },
                    leading = { SettingsIcon(Symbols.Palette) },
                    onClick = { if (me.isPremium) choosingColor = true else premiumFor = tr("a profile colour", "цвет профиля") }
                )
            item(
                    title = tr("Emoji status", "Эмодзи-статус"),
                    summary = if (me.isPremium) {
                        if (me.emojiStatusId != null) tr("After your name", "После вашего имени") else tr("None", "Нет")
                    } else {
                        tr("Telegram Premium", "Telegram Premium")
                    },
                    leading = { SettingsIcon(Symbols.AddReaction) },
                    onClick = { if (me.isPremium) choosingStatus = true else premiumFor = tr("an emoji status", "эмодзи-статус") }
                )
        }
        if (me.isPremium) {
            SettingsGroup {
                item(
                        title = tr("Telegram Premium", "Telegram Premium"),
                        leading = { SettingsIcon(Symbols.WorkspacePremium, IconTone.Tertiary) },
                        onClick = {}
                    )
            }
        }
        if (accounts != null) {
            AccountsGroup(accounts = accounts, onSwitch = onSwitchAccount, onAdd = onAddAccount)
        }
    }
    }
}

@Composable
private fun ProfileIdentityHeader(me: TelegramUser, pickPhoto: () -> Unit) {
    com.telegramyou.app.ui.people.ProfileHeader(color = me.profileColor) {
        Column(
            Modifier.fillMaxWidth().padding(vertical = if (me.profileColor != null) 20.dp else 0.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AvatarBubble(
                title = me.displayName, seed = me.avatarColor, size = 120.dp,
                photoPath = me.photoPath,
                modifier = Modifier.clip(CircleShape).clickable(onClick = pickPhoto)
            )
            com.telegramyou.app.ui.people.NameWithStatus(
                name = me.displayName, emojiStatusId = me.emojiStatusId,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold, statusSize = 32.dp
            )
            Text(tr("online", "в сети"), style = MaterialTheme.typography.bodyLarge,
                color = if (me.profileColor != null) androidx.compose.material3.LocalContentColor.current
                    else MaterialTheme.colorScheme.primary)
        }
    }
}

/**
 * The phone's other accounts, a tap from being the one in use, and adding
 * one (2.3) — under the profile, as the official client puts them under
 * its own: this page is the account in use, and the group is the others.
 */
@Composable
private fun AccountsGroup(
    accounts: com.telegramyou.app.telegram.accounts.Accounts,
    onSwitch: (Int) -> Unit,
    onAdd: () -> Unit
) {
    val others = accounts.others
    if (others.isEmpty() && !accounts.canAdd) return
    SettingsGroup(title = tr("Accounts", "Аккаунты")) {
        others.forEach { slot ->
            item(
                title = slot.name.ifBlank { tr("Telegram account", "Аккаунт Telegram") },
                summary = slot.phone.takeIf { it.isNotBlank() }?.let { PhoneEntry.format(it) },
                leading = {
                    AvatarBubble(
                        title = slot.name.ifBlank { "?" },
                        seed = slot.userId,
                        size = 40.dp,
                        photoPath = slot.photoPath
                    )
                },
                onClick = { onSwitch(slot.id) }
            )
        }
        if (accounts.canAdd) {
            item(
                title = tr("Add account", "Добавить аккаунт"),
                leading = { SettingsIcon(Symbols.PersonAdd) },
                onClick = onAdd
            )
        }
    }
}

@Composable
private fun ProfileAction(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    interactionSource: MutableInteractionSource,
    modifier: Modifier
) {
    FilledTonalButton(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        contentPadding = PaddingValues(vertical = 12.dp),
        interactionSource = interactionSource,
        modifier = modifier
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, contentDescription = null)
            Spacer(Modifier.height(4.dp))
            Text(label, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/**
 * Name, bio and username in Material's full-screen dialog, Save in its bar.
 * The rules for what can be saved are `:core`'s, arriving in [profile].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProfileEditor(
    profile: ProfileUiState,
    onDraftChange: (ProfileDraft) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit
) {
    val draft = profile.draft
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(
            containerColor = settingsBackground(),
            topBar = {
                TopAppBar(
                    title = { Text(tr("Edit profile", "Редактировать профиль")) },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) { Icon(Symbols.Close, contentDescription = tr("Close", "Закрыть")) }
                    },
                    actions = {
                        if (profile.isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.padding(end = 16.dp).size(20.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            TextButton(onClick = onSave, enabled = profile.canSave) { Text(tr("Save", "Сохранить")) }
                        }
                    }
                )
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    // The bio is the last field and the keyboard is tall.
                    .imePadding()
                    .padding(vertical = 8.dp)
            ) {
                ProfileTextField(
                    value = draft.firstName,
                    onValueChange = { onDraftChange(draft.copy(firstName = it)) },
                    label = tr("First name", "Имя"),
                    error = profile.problemFor(ProfileField.FirstName),
                    enabled = !profile.isSaving
                )
                ProfileTextField(
                    value = draft.lastName,
                    onValueChange = { onDraftChange(draft.copy(lastName = it)) },
                    label = tr("Last name", "Фамилия"),
                    error = profile.problemFor(ProfileField.LastName),
                    enabled = !profile.isSaving
                )
                ProfileTextField(
                    value = draft.bio,
                    onValueChange = { onDraftChange(draft.copy(bio = it)) },
                    label = tr("Bio", "О себе"),
                    error = profile.problemFor(ProfileField.Bio),
                    enabled = !profile.isSaving,
                    singleLine = false,
                    // A counter rather than silence: seventy characters is
                    // short enough that running out is a normal thing to do.
                    counter = "${draft.bio.trim().length}/$MAX_BIO_LENGTH"
                )
                ProfileTextField(
                    value = draft.username,
                    onValueChange = { onDraftChange(draft.copy(username = it)) },
                    label = tr("Username", "Имя пользователя"),
                    error = profile.problemFor(ProfileField.Username),
                    enabled = !profile.isSaving,
                    prefix = "@",
                    counter = if (draft.username.isBlank()) {
                        tr("People can find you by username. Leave it empty to have none", "По имени пользователя вас смогут найти. Оставьте пустым, чтобы его не было")
                    } else {
                        null
                    }
                )
            }
        }
    }
}

/**
 * The profile as a QR code: the photo, the code for its t.me link and the
 * username under it, and Share. Without a username there is no link to
 * encode, and the screen says so and offers to set one.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProfileQr(me: TelegramUser, link: String?, onSetUsername: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            topBar = {
                TopAppBar(
                    title = { Text(tr("QR code", "QR-код")) },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) { Icon(Symbols.Close, contentDescription = tr("Close", "Закрыть")) }
                    }
                )
            }
        ) { padding ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp)
            ) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                    shape = MaterialTheme.shapes.extraLarge
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(24.dp)
                    ) {
                        AvatarBubble(title = me.displayName, seed = me.avatarColor, size = 72.dp, photoPath = me.photoPath)
                        Spacer(Modifier.height(16.dp))
                        if (link != null) {
                            QrCode(content = link, size = 220.dp)
                            Spacer(Modifier.height(16.dp))
                            Text(
                                "@${me.username.orEmpty().uppercase()}",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                        } else {
                            Text(
                                tr("Set a username, and your QR code will open your profile for anyone who scans it", "Задайте имя пользователя — и ваш QR-код откроет профиль любому, кто его отсканирует"),
                                style = MaterialTheme.typography.bodyLarge,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
                if (link != null) {
                    Button(
                        onClick = {
                            val send = Intent(Intent.ACTION_SEND)
                                .setType("text/plain")
                                .putExtra(Intent.EXTRA_TEXT, link)
                            context.startActivity(Intent.createChooser(send, null))
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Symbols.Share, contentDescription = null)
                        Spacer(Modifier.size(8.dp))
                        Text(tr("Share QR code", "Поделиться QR-кодом"))
                    }
                } else {
                    Button(onClick = onSetUsername, modifier = Modifier.fillMaxWidth()) { Text(tr("Set a username", "Задать имя пользователя")) }
                }
            }
        }
    }
}

/**
 * One field of the form.
 *
 * Named ProfileTextField and not ProfileField because [ProfileField] is the
 * enum naming which field this is, and the two live in the same package — one
 * in `:core`, one here.
 *
 * [error] wins over [counter] in the supporting slot, because a field that is
 * wrong has something more useful to say than how long it is.
 */
@Composable
private fun ProfileTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    error: String?,
    enabled: Boolean,
    singleLine: Boolean = true,
    prefix: String? = null,
    counter: String? = null
) {
    val supporting = error ?: counter
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            // Named after its label, for TalkBack and the UI test alike.
            .semantics { contentDescription = label },
        label = { Text(label) },
        enabled = enabled,
        singleLine = singleLine,
        // isError rather than a red Text underneath: this recolours the
        // border and the label together and announces the message to a screen
        // reader as the field's own error.
        isError = error != null,
        supportingText = supporting?.let { { Text(it) } },
        prefix = prefix?.let { { Text(it) } }
    )
}
