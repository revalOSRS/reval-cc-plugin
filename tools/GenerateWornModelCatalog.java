import net.runelite.cache.*;
import net.runelite.cache.fs.*;
import net.runelite.cache.definitions.*;
import java.io.*;
public class GenerateWornModelCatalog {
 // Run with RuneLite's cache library on the classpath, against a COPY of a cache:
 // java -cp "$CACHE_CLASSPATH" tools/GenerateWornModelCatalog.java /tmp/cache-copy path/to/worn-models.csv
 // This emits item/model IDs only; no game model assets are bundled with the plugin.
 public static void main(String[] args) throws Exception {
  if(args.length != 2) throw new IllegalArgumentException("Expected copied cache directory and output CSV path");
  try(Store store=new Store(new File(args[0]))) {
   store.load(); ItemManager items=new ItemManager(store); items.load();items.link();
   try(PrintWriter out=new PrintWriter(args[1])) {
    out.println("# Equipment model IDs. item,male,female");
    for(ItemDefinition i:items.getItems())if((i.wearPos1==1||i.wearPos1==3)&&i.maleModel0>=0&&i.notedTemplate<0&&i.placeholderTemplateId<0)out.println(i.id+","+i.maleModel0+","+i.femaleModel0);
   }
  }
 }
}
