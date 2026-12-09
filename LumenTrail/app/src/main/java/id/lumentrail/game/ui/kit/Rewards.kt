package id.lumentrail.game.ui.kit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.lumentrail.game.data.Reward
import id.lumentrail.game.domain.Item

/** A compact receipt of everything a reward granted. */
@Composable
fun RewardList(reward: Reward, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (reward.xp > 0) RewardRow({ PixelText("XP", size = 8.sp, color = Px.Blue) }, "+${reward.xp} XP")
        if (reward.dust > 0) RewardRow({ ArtImage(Arts.dust, Modifier.size(20.dp)) }, "+${reward.dust} Stardust")
        if (reward.candy > 0) RewardRow({ ArtImage(Arts.candy, Modifier.size(20.dp)) }, "+${reward.candy} Candy")
        (reward.items.entries + reward.levelItems.entries).groupBy({ it.key }, { it.value }).forEach { (item, counts) ->
            RewardRow({ ItemIcon(item, Modifier.size(24.dp)) }, "+${counts.sum()} ${item.label}")
        }
        reward.eggKm?.let { km -> RewardRow({ ArtImage(Arts.egg, Modifier.size(22.dp)) }, "A $km km Egg!") }
    }
}

@Composable
private fun RewardRow(icon: @Composable () -> Unit, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.foundation.layout.Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) { icon() }
        Spacer(Modifier.width(8.dp))
        BodyText(text, size = 17.sp)
    }
}

/** Icon for a quest reward id: an [Item] id or "dust". */
@Composable
fun rewardIcon(reward: String, modifier: Modifier) {
    val item = Item.entries.firstOrNull { it.id == reward }
    if (item != null) ItemIcon(item, modifier) else ArtImage(Arts.dust, modifier)
}
