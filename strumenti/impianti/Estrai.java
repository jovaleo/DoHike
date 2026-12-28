import java.io.*; import java.util.*;
import org.mapsforge.core.model.*; import org.mapsforge.core.util.*;
import org.mapsforge.map.reader.MapFile; import org.mapsforge.map.datastore.*;
/** Estrae gli impianti a fune: args: zoom latMin lonMin latMax lonMax file.map */
public class Estrai { public static void main(String[] a) throws Exception {
  byte z=Byte.parseByte(a[0]); double s=Double.parseDouble(a[1]),w=Double.parseDouble(a[2]),n=Double.parseDouble(a[3]),e=Double.parseDouble(a[4]);
  MapFile m=new MapFile(new File(a[5])); BoundingBox b=m.boundingBox();
  System.err.println(b+" zoom "+m.getMapFileInfo().zoomLevelMin+"-"+m.getMapFileInfo().zoomLevelMax);
  s=Math.max(s,b.minLatitude);n=Math.min(n,b.maxLatitude);w=Math.max(w,b.minLongitude);e=Math.min(e,b.maxLongitude);
  Set<String> visti=new HashSet<>();
  int x0=MercatorProjection.longitudeToTileX(w,z),x1=MercatorProjection.longitudeToTileX(e,z),y0=MercatorProjection.latitudeToTileY(n,z),y1=MercatorProjection.latitudeToTileY(s,z);
  for(int y=y0;y<=y1;y++) for(int x=x0;x<=x1;x++){ Tile t=new Tile(x,y,z,256); if(!m.supportsTile(t)) continue;
    MapReadResult r=m.readMapData(t); if(r==null) continue;
    for(Way v:r.ways){ boolean f=false; for(Tag g:v.tags) if(g.key.equals("aerialway")) f=true; if(!f) continue;
      StringBuilder o=new StringBuilder(); for(Tag g:v.tags) o.append(g.key).append('=').append(g.value).append(';'); o.append('\t');
      for(LatLong p:v.latLongs[0]) o.append(String.format(Locale.ROOT,"%.6f,%.6f ",p.latitude,p.longitude));
      if(visti.add(o.toString())) System.out.println(x+"/"+y+"\t"+o); } } } }
