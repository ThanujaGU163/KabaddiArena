package com.kabaddiarena.app

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            KabaddiArenaTheme {
                KabaddiArenaApp(AppDatabase.get(this))
            }
        }
    }
}

@Entity(tableName = "players")
data class PlayerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val position: String,
    val teamName: String = ""
)

@Entity(tableName = "matches")
data class MatchEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val playerId: Long,
    val playerName: String,
    val opponent: String,
    val matchDate: String,
    val videoLink: String = "",
    val isFinished: Boolean = false
)

@Entity(tableName = "actions")
data class ActionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val matchId: Long,
    val actionType: String,
    val points: Int,
    val isRaidAttempt: Boolean,
    val isRaidSuccess: Boolean,
    val isTackleAttempt: Boolean,
    val isTackleSuccess: Boolean,
    val x: Float,
    val y: Float,
    val createdAt: Long = System.currentTimeMillis()
)

@Dao
interface KabaddiDao {
    @Query("SELECT * FROM players ORDER BY id")
    suspend fun players(): List<PlayerEntity>

    @Insert
    suspend fun insertPlayer(player: PlayerEntity): Long

    @Update
    suspend fun updatePlayer(player: PlayerEntity)

    @Insert
    suspend fun insertMatch(match: MatchEntity): Long

    @Update
    suspend fun updateMatch(match: MatchEntity)

    @Query("SELECT * FROM matches ORDER BY id DESC")
    suspend fun matches(): List<MatchEntity>

    @Query("SELECT * FROM matches WHERE id = :matchId LIMIT 1")
    suspend fun match(matchId: Long): MatchEntity?

    @Insert
    suspend fun insertAction(action: ActionEntity)

    @Query("SELECT * FROM actions WHERE matchId = :matchId ORDER BY id")
    suspend fun actions(matchId: Long): List<ActionEntity>

    @Query("SELECT * FROM actions ORDER BY id")
    suspend fun allActions(): List<ActionEntity>

    @Query("DELETE FROM actions WHERE id = (SELECT id FROM actions WHERE matchId = :matchId ORDER BY id DESC LIMIT 1)")
    suspend fun undoLastAction(matchId: Long)
}

@Database(entities = [PlayerEntity::class, MatchEntity::class, ActionEntity::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): KabaddiDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "kabaddi_arena.db"
                ).build().also { instance = it }
            }
        }
    }
}

sealed class Screen {
    data object Home : Screen()
    data object Profile : Screen()
    data object Setup : Screen()
    data class Logger(val matchId: Long) : Screen()
    data class Card(val matchId: Long) : Screen()
    data object Stats : Screen()
}

data class MatchSummary(
    val totalPoints: Int,
    val raidSuccess: String,
    val tackleSuccess: String,
    val badge: String
)

private val Mud = Color(0xFF7C4A25)
private val Clay = Color(0xFFD96C32)
private val Teal = Color(0xFF087F8C)
private val Lime = Color(0xFFC7F34A)
private val Ink = Color(0xFF14120F)
private val Paper = Color(0xFFFFFAF0)
private val Rose = Color(0xFFC83E4D)

@Composable
fun KabaddiArenaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = androidx.compose.material3.lightColorScheme(
            primary = Mud,
            secondary = Teal,
            background = Color(0xFFF4EAD8),
            surface = Paper,
            onSurface = Ink
        ),
        content = content
    )
}

@Composable
fun KabaddiArenaApp(db: AppDatabase) {
    val scope = rememberCoroutineScope()
    val dao = db.dao()
    var screen by remember { mutableStateOf<Screen>(Screen.Home) }
    var players by remember { mutableStateOf<List<PlayerEntity>>(emptyList()) }
    var matches by remember { mutableStateOf<List<MatchEntity>>(emptyList()) }
    val actions = remember { mutableStateListOf<ActionEntity>() }

    fun refreshAll() {
        scope.launch {
            val existing = dao.players()
            if (existing.isEmpty()) {
                dao.insertPlayer(PlayerEntity(name = "New Player", position = "Raider", teamName = ""))
            }
            players = dao.players()
            matches = dao.matches()
        }
    }

    fun loadActions(matchId: Long) {
        scope.launch {
            actions.clear()
            actions.addAll(dao.actions(matchId))
        }
    }

    LaunchedEffect(Unit) { refreshAll() }

    Surface(Modifier.fillMaxSize(), color = Color(0xFFF4EAD8)) {
        when (val current = screen) {
            Screen.Home -> HomeScreen(
                onStart = { screen = Screen.Setup },
                onStats = { refreshAll(); screen = Screen.Stats },
                onProfile = { screen = Screen.Profile }
            )
            Screen.Profile -> ProfileScreen(
                player = players.firstOrNull(),
                onSave = { player ->
                    scope.launch {
                        if (player.id == 0L) dao.insertPlayer(player) else dao.updatePlayer(player)
                        refreshAll()
                        screen = Screen.Home
                    }
                },
                onBack = { screen = Screen.Home }
            )
            Screen.Setup -> MatchSetupScreen(
                players = players,
                onBack = { screen = Screen.Home },
                onStart = { player, opponent, date ->
                    scope.launch {
                        val matchId = dao.insertMatch(
                            MatchEntity(
                                playerId = player.id,
                                playerName = player.name,
                                opponent = opponent,
                                matchDate = date
                            )
                        )
                        loadActions(matchId)
                        refreshAll()
                        screen = Screen.Logger(matchId)
                    }
                }
            )
            is Screen.Logger -> LiveLoggerScreen(
                matchId = current.matchId,
                actions = actions,
                onAction = { action ->
                    scope.launch {
                        dao.insertAction(action.copy(matchId = current.matchId))
                        loadActions(current.matchId)
                    }
                },
                onUndo = {
                    scope.launch {
                        dao.undoLastAction(current.matchId)
                        loadActions(current.matchId)
                    }
                },
                onEnd = {
                    scope.launch {
                        val match = dao.match(current.matchId)
                        if (match != null) dao.updateMatch(match.copy(isFinished = true))
                        refreshAll()
                        screen = Screen.Card(current.matchId)
                    }
                }
            )
            is Screen.Card -> PerformanceCardScreen(
                matchId = current.matchId,
                dao = dao,
                onBackHome = { refreshAll(); screen = Screen.Home },
                onStats = { refreshAll(); screen = Screen.Stats }
            )
            Screen.Stats -> StatsScreen(
                matches = matches,
                dao = dao,
                onBack = { screen = Screen.Home },
                onOpenMatch = { screen = Screen.Card(it) }
            )
        }
    }
}

@Composable
fun HomeScreen(onStart: () -> Unit, onStats: () -> Unit, onProfile: () -> Unit) {
    Page {
        Spacer(Modifier.height(40.dp))
        Text("Kabaddi-Arena", fontSize = 34.sp, fontWeight = FontWeight.Black, color = Ink)
        Text("Your Personal Kabaddi Scout", fontSize = 18.sp, color = Teal, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(28.dp))
        Button(onClick = onStart, modifier = Modifier.fillMaxWidth().height(56.dp)) {
            Text("Start New Match", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
        OutlinedButton(onClick = onStats, modifier = Modifier.fillMaxWidth().height(54.dp)) {
            Text("View My Stats")
        }
        OutlinedButton(onClick = onProfile, modifier = Modifier.fillMaxWidth().height(54.dp)) {
            Text("Player Profile Settings")
        }
    }
}

@Composable
fun ProfileScreen(player: PlayerEntity?, onSave: (PlayerEntity) -> Unit, onBack: () -> Unit) {
    var name by remember(player) { mutableStateOf(player?.name ?: "") }
    var position by remember(player) { mutableStateOf(player?.position ?: "Raider") }
    var team by remember(player) { mutableStateOf(player?.teamName ?: "") }

    Page {
        Title("Player Profile Creation")
        OutlinedTextField(name, { name = it }, label = { Text("Player Name") }, modifier = Modifier.fillMaxWidth())
        Text("Primary Position", fontWeight = FontWeight.Bold)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val positionOptions = listOf("Raider", "Defender", "All-Rounder")
            positionOptions.forEach { option ->
                ChoiceChip(option, selected = position == option) { position = option }
            }
        }
        OutlinedTextField(team, { team = it }, label = { Text("Team Name (optional)") }, modifier = Modifier.fillMaxWidth())
        Button(
            onClick = { onSave(PlayerEntity(player?.id ?: 0, name.ifBlank { "New Player" }, position, team)) },
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) {
            Text("Save Profile")
        }
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("Back") }
    }
}

@Composable
fun MatchSetupScreen(
    players: List<PlayerEntity>,
    onBack: () -> Unit,
    onStart: (PlayerEntity, String, String) -> Unit
) {
    var opponent by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(today()) }
    var playerId by remember(players) { mutableLongStateOf(players.firstOrNull()?.id ?: 0L) }
    val selected = players.firstOrNull { it.id == playerId } ?: players.firstOrNull()

    Page {
        Title("Match Setup")
        OutlinedTextField(opponent, { opponent = it }, label = { Text("Opponent Team Name") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(date, { date = it }, label = { Text("Match Date") }, modifier = Modifier.fillMaxWidth())
        Text("Select Player Profile", fontWeight = FontWeight.Bold)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            players.forEach { player ->
                ChoiceChip(player.name, selected = player.id == playerId) { playerId = player.id }
            }
        }
        Button(
            enabled = selected != null,
            onClick = { selected?.let { onStart(it, opponent.ifBlank { "Unknown Opponent" }, date) } },
            modifier = Modifier.fillMaxWidth().height(56.dp)
        ) {
            Text("Start Logging", fontSize = 17.sp, fontWeight = FontWeight.Bold)
        }
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("Back") }
    }
}

@Composable
fun LiveLoggerScreen(
    matchId: Long,
    actions: List<ActionEntity>,
    onAction: (ActionEntity) -> Unit,
    onUndo: () -> Unit,
    onEnd: () -> Unit
) {
    val summary = summarize(actions)
    Page {
        Title("Live Logger")
        ScoreStrip(summary)
        LoggerButton("Empty Raid", Clay) { onAction(newAction(matchId, "Empty Raid", 0, raidAttempt = true, raidSuccess = false)) }
        LoggerButton("Touch Point", Mud) { onAction(newAction(matchId, "Touch Point", 1, raidAttempt = true, raidSuccess = true)) }
        LoggerButton("Bonus Point", Teal) { onAction(newAction(matchId, "Bonus Point", 1, raidAttempt = true, raidSuccess = true)) }
        LoggerButton("Super Tackle", Rose) { onAction(newAction(matchId, "Super Tackle", 2, tackleAttempt = true, tackleSuccess = true)) }
        LoggerButton("Tackle Success", Ink) { onAction(newAction(matchId, "Tackle Success", 1, tackleAttempt = true, tackleSuccess = true)) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = onUndo, modifier = Modifier.weight(1f).height(52.dp)) { Text("Undo") }
            Button(onClick = onEnd, modifier = Modifier.weight(1f).height(52.dp)) { Text("End Match") }
        }
        Heatmap(actions)
    }
}

@Composable
fun PerformanceCardScreen(matchId: Long, dao: KabaddiDao, onBackHome: () -> Unit, onStats: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var match by remember { mutableStateOf<MatchEntity?>(null) }
    var actions by remember { mutableStateOf<List<ActionEntity>>(emptyList()) }
    var video by remember { mutableStateOf("") }

    fun refresh() {
        scope.launch {
            match = dao.match(matchId)
            actions = dao.actions(matchId)
            video = match?.videoLink.orEmpty()
        }
    }

    LaunchedEffect(matchId) { refresh() }
    val current = match
    val summary = summarize(actions)

    Page {
        Title("Performance Card")
        if (current != null) {
            CardBlock(background = Ink) {
                Text(current.playerName, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Black)
                Text("vs ${current.opponent} | ${current.matchDate}", color = Color.White.copy(alpha = 0.78f))
                Spacer(Modifier.height(10.dp))
                Text("Total Points: ${summary.totalPoints}", color = Lime, fontSize = 24.sp, fontWeight = FontWeight.Black)
                Text("Raid Success: ${summary.raidSuccess}", color = Color.White)
                Text("Tackle Success: ${summary.tackleSuccess}", color = Color.White)
                Badge(summary.badge)
            }
            OutlinedTextField(video, { video = it }, label = { Text("Attach Video Link / Best Raid URL") }, modifier = Modifier.fillMaxWidth())
            Button(onClick = {
                scope.launch {
                    dao.updateMatch(current.copy(videoLink = video))
                    sharePerformanceCard(context, current, summary)
                }
            }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text("Share as Image")
            }
            OutlinedButton(onClick = onStats, modifier = Modifier.fillMaxWidth()) { Text("View My Stats") }
            OutlinedButton(onClick = onBackHome, modifier = Modifier.fillMaxWidth()) { Text("Home") }
        }
    }
}

@Composable
fun StatsScreen(matches: List<MatchEntity>, dao: KabaddiDao, onBack: () -> Unit, onOpenMatch: (Long) -> Unit) {
    val scope = rememberCoroutineScope()
    var allActions by remember { mutableStateOf<List<ActionEntity>>(emptyList()) }
    var pointsByMatch by remember { mutableStateOf<List<Pair<Long, Int>>>(emptyList()) }

    LaunchedEffect(matches) {
        scope.launch {
            allActions = dao.allActions()
            pointsByMatch = matches.reversed().map { match -> match.id to dao.actions(match.id).sumOf { it.points } }
        }
    }

    Page {
        Title("Stats / History")
        Text("Point Graph", fontWeight = FontWeight.Black)
        PointGraph(pointsByMatch.map { it.second })
        Text("Player Heatmap", fontWeight = FontWeight.Black)
        Heatmap(allActions)
        Text("Past Matches", fontWeight = FontWeight.Black)
        matches.forEach { match ->
            val total = pointsByMatch.firstOrNull { it.first == match.id }?.second ?: 0
            CardBlock(modifier = Modifier.clickable { onOpenMatch(match.id) }) {
                Text("${match.playerName} vs ${match.opponent}", fontWeight = FontWeight.Black)
                Text("${match.matchDate} | Total Points: $total", color = Ink.copy(alpha = 0.68f))
            }
        }
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("Back") }
    }
}

@Composable
fun Page(content: @Composable ColumnScope.() -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = { item { Column(verticalArrangement = Arrangement.spacedBy(12.dp), content = content) } }
    )
}

@Composable
fun Title(text: String) {
    Column {
        Text("Kabaddi-Arena", color = Teal, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Text(text, color = Ink, fontSize = 26.sp, fontWeight = FontWeight.Black)
    }
}

@Composable
fun CardBlock(modifier: Modifier = Modifier, background: Color = Paper, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = background),
        shape = RoundedCornerShape(8.dp),
        elevation = CardDefaults.cardElevation(2.dp)
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
    }
}

@Composable
fun ChoiceChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (selected) Ink else Paper,
            contentColor = if (selected) Color.White else Ink
        ),
        shape = RoundedCornerShape(8.dp)
    ) {
        Text(label)
    }
}

@Composable
fun LoggerButton(label: String, color: Color, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(68.dp),
        colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = Color.White),
        shape = RoundedCornerShape(8.dp)
    ) {
        Text(label, fontSize = 20.sp, fontWeight = FontWeight.Black)
    }
}

@Composable
fun ScoreStrip(summary: MatchSummary) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MiniStat("Points", summary.totalPoints.toString(), Modifier.weight(1f))
        MiniStat("Raid", summary.raidSuccess, Modifier.weight(1f))
        MiniStat("Tackle", summary.tackleSuccess, Modifier.weight(1f))
    }
}

@Composable
fun MiniStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier.background(Ink, RoundedCornerShape(8.dp)).padding(10.dp)) {
        Text(label, color = Color.White.copy(alpha = 0.72f), fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Text(value, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black)
    }
}

@Composable
fun Badge(text: String) {
    Text(
        text,
        color = Ink,
        fontWeight = FontWeight.Black,
        modifier = Modifier.background(Lime, RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 8.dp)
    )
}

@Composable
fun Heatmap(actions: List<ActionEntity>) {
    Canvas(
        modifier = Modifier.fillMaxWidth().height(210.dp).background(Clay, RoundedCornerShape(8.dp)).border(4.dp, Paper, RoundedCornerShape(8.dp))
    ) {
        drawLine(Paper, Offset(size.width / 2f, 14f), Offset(size.width / 2f, size.height - 14f), strokeWidth = 5f)
        drawRect(Mud.copy(alpha = 0.35f), topLeft = Offset(0f, 0f), size = androidx.compose.ui.geometry.Size(size.width / 2f, size.height))
        drawRect(Teal.copy(alpha = 0.22f), topLeft = Offset(size.width / 2f, 0f), size = androidx.compose.ui.geometry.Size(size.width / 2f, size.height))
        actions.forEach {
            drawCircle(if (it.isRaidAttempt) Lime else Rose, radius = 10f, center = Offset(size.width * it.x, size.height * it.y))
        }
    }
}

@Composable
fun PointGraph(points: List<Int>) {
    Canvas(modifier = Modifier.fillMaxWidth().height(170.dp).background(Color.White, RoundedCornerShape(8.dp)).padding(10.dp)) {
        if (points.isEmpty()) return@Canvas
        val maxPoints = (points.maxOrNull() ?: 1).coerceAtLeast(1)
        val stepX = if (points.size == 1) size.width else size.width / (points.size - 1)
        val path = Path()
        points.forEachIndexed { index, point ->
            val x = stepX * index
            val y = size.height - (point.toFloat() / maxPoints) * (size.height - 18f) - 9f
            if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
            drawCircle(Teal, radius = 7f, center = Offset(x, y))
        }
        drawPath(path, Teal, style = Stroke(width = 5f))
    }
}

fun summarize(actions: List<ActionEntity>): MatchSummary {
    val totalPoints = actions.sumOf { it.points }
    val raidAttempts = actions.count { it.isRaidAttempt }
    val raidSuccess = actions.count { it.isRaidSuccess }
    val tackleAttempts = actions.count { it.isTackleAttempt }
    val tackleSuccess = actions.count { it.isTackleSuccess }
    val raidRateNumber = if (raidAttempts == 0) null else (raidSuccess * 100) / raidAttempts
    val tackleRateNumber = if (tackleAttempts == 0) null else (tackleSuccess * 100) / tackleAttempts
    val badge = when {
        (raidRateNumber ?: 0) > 60 -> "Top Raider"
        (tackleRateNumber ?: 0) > 60 -> "Defensive Wall"
        totalPoints >= 5 -> "Impact Player"
        else -> "Developing Talent"
    }
    return MatchSummary(
        totalPoints = totalPoints,
        raidSuccess = raidRateNumber?.let { "$it%" } ?: "N/A",
        tackleSuccess = tackleRateNumber?.let { "$it%" } ?: "N/A",
        badge = badge
    )
}

fun newAction(
    matchId: Long,
    type: String,
    points: Int,
    raidAttempt: Boolean = false,
    raidSuccess: Boolean = false,
    tackleAttempt: Boolean = false,
    tackleSuccess: Boolean = false
): ActionEntity {
    val raidX = listOf(0.18f, 0.28f, 0.38f).random()
    val tackleX = listOf(0.62f, 0.74f, 0.86f).random()
    return ActionEntity(
        matchId = matchId,
        actionType = type,
        points = points,
        isRaidAttempt = raidAttempt,
        isRaidSuccess = raidSuccess,
        isTackleAttempt = tackleAttempt,
        isTackleSuccess = tackleSuccess,
        x = if (raidAttempt) raidX else tackleX,
        y = listOf(0.28f, 0.50f, 0.72f).random()
    )
}

fun today(): String = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault()).format(Date())

fun sharePerformanceCard(context: Context, match: MatchEntity, summary: MatchSummary) {
    val bitmap = Bitmap.createBitmap(1000, 620, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    canvas.drawColor(AndroidColor.rgb(20, 18, 15))
    paint.color = AndroidColor.rgb(124, 74, 37)
    canvas.drawRoundRect(45f, 45f, 955f, 575f, 28f, 28f, paint)
    paint.color = AndroidColor.rgb(199, 243, 74)
    paint.textSize = 34f
    paint.isFakeBoldText = true
    canvas.drawText("KABADDI-ARENA PERFORMANCE CARD", 80f, 115f, paint)
    paint.color = AndroidColor.WHITE
    paint.textSize = 64f
    canvas.drawText(match.playerName, 80f, 205f, paint)
    paint.textSize = 34f
    paint.isFakeBoldText = false
    canvas.drawText("vs ${match.opponent} | ${match.matchDate}", 80f, 270f, paint)
    paint.textSize = 44f
    paint.isFakeBoldText = true
    canvas.drawText("Total Points: ${summary.totalPoints}", 80f, 360f, paint)
    canvas.drawText("Raid Success: ${summary.raidSuccess}", 80f, 430f, paint)
    canvas.drawText("Tackle Success: ${summary.tackleSuccess}", 80f, 500f, paint)
    paint.color = AndroidColor.rgb(199, 243, 74)
    canvas.drawText(summary.badge, 650f, 500f, paint)

    val dir = File(context.cacheDir, "shared").apply { mkdirs() }
    val file = File(dir, "performance-card.png")
    FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    val uri = FileProvider.getUriForFile(context, "com.kabaddiarena.app.fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Share Performance Card"))
}
