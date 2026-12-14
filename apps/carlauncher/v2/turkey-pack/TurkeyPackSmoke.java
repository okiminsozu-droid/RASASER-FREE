import btools.router.*;
import btools.mapaccess.PhysicalFile;
import java.io.File;
import java.util.Arrays;
public class TurkeyPackSmoke {
  public static void main(String[] args) throws Exception {
    File dir=new File(args[1]);
    File[] files=dir.listFiles((d,n)->n.endsWith(".rd5"));
    if(files==null||files.length!=8)throw new IllegalStateException("Missing RD5");
    for(File f:files){String error=PhysicalFile.checkFileIntegrity(f);if(error!=null)throw new IllegalStateException(error);System.out.println("Validated: "+f.getName());}
    test(args,"Izmir-Manisa",27.1428,38.4237,27.4289,38.6191,20,90);
    test(args,"Istanbul-Ankara",28.9784,41.0082,32.8597,39.9334,350,650);
    test(args,"Antalya-Konya",30.7133,36.8969,32.4846,37.8746,180,450);
    test(args,"Samsun-Ordu",36.3361,41.2867,37.8797,40.9862,100,250);
    test(args,"Erzurum-Kars",41.2769,39.9055,43.0975,40.6013,150,350);
    test(args,"Gaziantep-Sanliurfa",37.3781,37.0662,38.7955,37.1674,100,250);
  }
  static void test(String[] args,String name,double x,double y,double xx,double yy,int min,int max){
    RoutingContext rc=new RoutingContext();rc.localFunction=args[0]+"/car-vario.brf";rc.memoryclass=48;
    RoutingEngine r=new RoutingEngine(null,null,new File(args[1]),new RoutingParamCollector().readPositions(new double[]{x,xx},new double[]{y,yy}),rc,RoutingEngine.BROUTER_ENGINEMODE_ROUTING);
    r.quite=true;r.doRun(45000);
    if(r.getErrorMessage()!=null)throw new IllegalStateException(name+": "+r.getErrorMessage());
    OsmTrack t=r.getFoundTrack();
    if(t==null||t.nodes.size()<2||t.distance<min*1000||t.distance>max*1000||t.getTotalSeconds()<=0)throw new IllegalStateException("Invalid route: "+name);
    System.out.println(name+": "+t.distance+" m; "+t.getTotalSeconds()+" s; "+t.nodes.size()+" points");
  }
}
