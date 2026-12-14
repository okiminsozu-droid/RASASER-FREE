import btools.router.*;
import java.io.File;
public class TurkeyRouteSmoke {
  public static void main(String[] args) {
    RoutingContext rc=new RoutingContext();
    rc.localFunction=args[0]+"/car-vario.brf"; rc.memoryclass=64;
    RoutingEngine r=new RoutingEngine(null,null,new File(args[1]),
      new RoutingParamCollector().readPositions(new double[]{27.1428,27.4289},new double[]{38.4237,38.6191}),rc,RoutingEngine.BROUTER_ENGINEMODE_ROUTING);
    r.quite=true;r.doRun(45000);
    if(r.getErrorMessage()!=null)throw new IllegalStateException(r.getErrorMessage());
    OsmTrack t=r.getFoundTrack();
    if(t==null || t.nodes.size()<2 || t.distance<20000 || t.distance>90000 || t.getTotalSeconds()<=0)throw new IllegalStateException("Unexpected route");
    System.out.println("Turkey offline Izmir-Manisa: "+t.distance+" metres; "+t.getTotalSeconds()+" seconds; "+t.nodes.size()+" nodes");
  }
}
