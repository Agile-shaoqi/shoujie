import com.shoujie.app.IcsCodec;
import java.util.ArrayList;
import java.util.List;

public class IcsCodecTest {
    public static void main(String[] args) throws Exception {
        List<IcsCodec.PlanItem> plans = new ArrayList<>();
        IcsCodec.PlanItem p = new IcsCodec.PlanItem();
        p.id = 1; p.title = "晨间阅读, 30 分钟"; p.category = "学习";
        p.startDate = "2026-12-28"; p.startMin = 7 * 60; p.endMin = 7 * 60 + 30; p.repeatType = "DAILY";
        plans.add(p);
        List<IcsCodec.CountdownItem> events = new ArrayList<>();
        IcsCodec.CountdownItem c = new IcsCodec.CountdownItem();
        c.id = 2; c.title = "跨年"; c.note = "一起看烟花"; c.date = "2026-12-31"; c.time = "23:30";
        events.add(c);
        IcsCodec.BuildResult built = IcsCodec.build(plans, events, 1766500000000L);
        if (built.planCount != 1 || built.countdownCount != 1) throw new AssertionError("count");
        if (!built.ics.contains("BEGIN:VEVENT") || !built.ics.contains("RRULE:FREQ=DAILY")) throw new AssertionError("build content");
        List<IcsCodec.PlanItem> advanced = new ArrayList<>();
        IcsCodec.PlanItem w = new IcsCodec.PlanItem();
        w.id = 3; w.title = "每周一三五"; w.startDate = "2026-12-28"; w.startMin = 8 * 60; w.endMin = 9 * 60;
        w.repeatType = "WEEKLY"; w.repeatWeekdays = 1 | 4 | 16;
        advanced.add(w);
        IcsCodec.PlanItem m = new IcsCodec.PlanItem();
        m.id = 4; m.title = "每月15日"; m.startDate = "2026-12-15"; m.startMin = 10 * 60; m.endMin = 11 * 60;
        m.repeatType = "MONTHLY"; m.repeatMonthDay = 15;
        advanced.add(m);
        IcsCodec.PlanItem n = new IcsCodec.PlanItem();
        n.id = 5; n.title = "每三天"; n.startDate = "2026-12-01"; n.startMin = 10 * 60; n.endMin = 11 * 60;
        n.repeatType = "INTERVAL"; n.repeatInterval = 3;
        advanced.add(n);
        IcsCodec.BuildResult adv = IcsCodec.build(advanced, null, 1766500000000L);
        if (adv.singleOnlyRepeats != 0 || !adv.ics.contains("FREQ=WEEKLY;BYDAY=MO,WE,FR")
                || !adv.ics.contains("FREQ=MONTHLY;BYMONTHDAY=15") || !adv.ics.contains("FREQ=DAILY;INTERVAL=3")) {
            throw new AssertionError("advanced rrule export: " + adv.ics);
        }
        List<IcsCodec.Event> parsed = IcsCodec.parse(built.ics);
        if (parsed.size() != 2) throw new AssertionError("size " + parsed.size());
        IcsCodec.Event first = parsed.get(0);
        if (!"晨间阅读, 30 分钟".equals(first.summary)) throw new AssertionError("summary " + first.summary);
        if (!"2026-12-28".equals(first.startDate()) || first.startMinuteOfDay() != 420) throw new AssertionError("time " + first.startDate() + " " + first.startMinuteOfDay());
        IcsCodec.Event second = parsed.get(1);
        if (!"跨年".equals(second.summary) || !second.description.startsWith("一起看烟花")
                || !second.description.contains("23:30")) throw new AssertionError("all-day:" + second.description);
        String folded = "BEGIN:VCALENDAR\r\nVERSION:2.0\r\nBEGIN:VEVENT\r\nUID:x\r\nSUMMARY:Hello\r\n  world\r\nDTSTART:20261224T090000Z\r\nDTEND:20261224T100000Z\r\nEND:VEVENT\r\nEND:VCALENDAR\r\n";
        List<IcsCodec.Event> fold = IcsCodec.parse(folded);
        if (fold.size() != 1 || !"Hello world".equals(fold.get(0).summary)) throw new AssertionError("fold");
        boolean bad = false;
        try { IcsCodec.parse("BEGIN:VCALENDAR\r\nVERSION:2.0\r\nEND:VCALENDAR\r\n"); }
        catch (IcsCodec.IcsException e) { bad = true; }
        if (!bad) throw new AssertionError("empty accepted");
        System.out.println("IcsCodecTest passed");
    }
}
