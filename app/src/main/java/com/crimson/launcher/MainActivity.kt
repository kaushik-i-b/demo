package com.crimson.launcher

import android.os.Bundle
import android.os.BatteryManager
import android.content.Intent
import android.provider.Settings
import android.content.ComponentName
import android.app.role.RoleManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

private val red = Color(0xFFFF294D)
private data class App(val label:String,val component:ComponentName)
class MainActivity: ComponentActivity() {
 private var apps by mutableStateOf(listOf<App>())
 private fun refresh(){ apps = packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0).map { App(it.loadLabel(packageManager).toString(),ComponentName(it.activityInfo.packageName,it.activityInfo.name)) }.filter { it.component.packageName != packageName }.distinctBy { it.component }.sortedBy { it.label.lowercase() } }
 override fun onResume(){ super.onResume(); refresh() }
 private fun launch(app:App){ runCatching { startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(app.component).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure { android.widget.Toast.makeText(this,"Unable to open app",0).show() } }
 override fun onCreate(savedInstanceState:Bundle?){ super.onCreate(savedInstanceState); refresh(); setContent { MaterialTheme(colorScheme=darkColorScheme(primary=red,background=Color.Black,surface=Color(0xFF111111))) { Screen() } } }
 @Composable private fun Screen(){
  var drawer by remember { mutableStateOf(false) }; var query by remember { mutableStateOf("") }; var now by remember { mutableStateOf(LocalDateTime.now()) }; var battery by remember { mutableIntStateOf(0) }
  val prefs=remember { getSharedPreferences("crimson",MODE_PRIVATE) }; var favorites by remember { mutableStateOf(prefs.getStringSet("favorites",emptySet())!!.toSet()) }
  LaunchedEffect(Unit){ while(true){ now=LocalDateTime.now(); battery=getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY); delay(1000) } }
  BackHandler(drawer){ drawer=false; query="" }
  Column(Modifier.fillMaxSize().background(Color.Black).systemBarsPadding().padding(20.dp)){
   Text("C R I M S O N  //  01",color=red,fontFamily=FontFamily.Monospace,fontSize=16.sp)
   Spacer(Modifier.height(24.dp))
   if(!drawer){
    Text(now.format(DateTimeFormatter.ofPattern("HH:mm")),fontSize=76.sp,color=Color.White,fontFamily=FontFamily.Monospace)
    Text(now.format(DateTimeFormatter.ofPattern("EEE • dd MMM yyyy")),color=red)
    Spacer(Modifier.height(24.dp)); Text("SYSTEM / BATTERY  $battery%",color=red,fontFamily=FontFamily.Monospace)
    LinearProgressIndicator(progress={battery.coerceIn(0,100)/100f},modifier=Modifier.fillMaxWidth().padding(vertical=12.dp),color=red,trackColor=Color.DarkGray)
    Text("PINNED APPLICATIONS",color=Color.Gray,fontSize=12.sp)
    LazyColumn(Modifier.weight(1f)){ items(apps.filter { it.component.flattenToString() in favorites }){ app -> AppRow(app,true,{launch(app)},{ favorites=favorites-app.component.flattenToString(); prefs.edit().putStringSet("favorites",favorites).apply() }) } }
    OutlinedButton(onClick={drawer=true},modifier=Modifier.fillMaxWidth()){Text("OPEN APPLICATION TERMINAL")}
    TextButton(onClick={ val rm=getSystemService(RoleManager::class.java); if(rm.isRoleAvailable(RoleManager.ROLE_HOME)&&!rm.isRoleHeld(RoleManager.ROLE_HOME)) startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_HOME),1) else startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) }){Text("Default launcher settings")}
   } else {
    OutlinedTextField(value=query,onValueChange={query=it},label={Text("Search applications")},singleLine=true,modifier=Modifier.fillMaxWidth())
    Text("Tap to open • Star to pin",color=Color.Gray,modifier=Modifier.padding(vertical=12.dp))
    LazyColumn(Modifier.weight(1f)){items(apps.filter { it.label.contains(query,true) }){app -> val key=app.component.flattenToString(); AppRow(app,key in favorites,{launch(app);drawer=false;query=""},{favorites=if(key in favorites) favorites-key else favorites+key; prefs.edit().putStringSet("favorites",favorites).apply()})}}
    TextButton(onClick={drawer=false;query=""}){Text("← HOME")}
   }
  }
 }
 @Composable private fun AppRow(app:App,pinned:Boolean,open:()->Unit,pin:()->Unit){ Row(Modifier.fillMaxWidth().padding(vertical=5.dp).border(1.dp,Color(0xFF40202A),RoundedCornerShape(10.dp)).clickable(onClick=open).padding(12.dp),verticalAlignment=Alignment.CenterVertically){ Box(Modifier.size(40.dp).border(1.dp,red,RoundedCornerShape(8.dp)),contentAlignment=Alignment.Center){Text(app.label.take(2).uppercase(),color=red,fontFamily=FontFamily.Monospace)}; Text(app.label,Modifier.weight(1f).padding(horizontal=12.dp),color=Color.White); TextButton(onClick=pin){Text(if(pinned) "★" else "☆",color=red,fontSize=22.sp)} } }
}
