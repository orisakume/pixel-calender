package app.pixelcalender;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

public final class MainActivity extends Activity {
    private static final int INK=0xfff4f3ff, MUTED=0xffccd4f4;
    private static final String[] VIEWS={"Day","Week","Month","Year"};
    private CalendarData data;
    private LocalDate selected=LocalDate.now();
    private LinearLayout body;
    private int mode=2, accent=0xffb9c7ff, halo=0xff5052a4;
    private String page="calendar";
    private Map<LocalDate,List<CalendarData.Holiday>> holidays;
    private Map<LocalDate,List<CalendarData.LinkedItem>> linked;
    private List<CalendarData.Entry> entries;
    private List<Organizer.Task> tasks;
    private ZoneId lastRenderedZone;
    private WeatherPlaces weatherPlaces;
    private Runnable afterCalendarPermission;

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        data=new CalendarData(this);
        if (saved!=null) {
            selected=LocalDate.parse(saved.getString("day"));
            page=saved.getString("page");
            mode=saved.getInt("mode");
        } else {
            selected = launchDay(getIntent());
        }
        if (!data.prefs.contains("region")) page="welcome";
        getWindow().setStatusBarColor(android.graphics.Color.TRANSPARENT);
        getWindow().setNavigationBarColor(android.graphics.Color.TRANSPARENT);
        render();
    }

    private LocalDate launchDay(Intent intent) {
        String date = intent.getStringExtra("day");
        if (date != null) {
            try {
                LocalDate requested = LocalDate.parse(date);
                if (requested.getYear() >= 1 && requested.getYear() <= 9999) return requested;
            } catch (DateTimeException ignored) {
                // A malformed deep link should open the calendar normally.
            }
        }
        return LocalDate.now();
    }

    @Override protected void onResume() {
        super.onResume();
        if (lastRenderedZone != null && !ZoneId.systemDefault().equals(lastRenderedZone)) render();
        if (data.prefs.contains("region")) {
            refreshHolidays(false);
            if (data.prefs.getBoolean("weatherEnabled", false)) refreshWeather(data.prefs.getString("weatherCity", ""), false);
        }
    }

    private void refreshHolidays(boolean force) {
        HolidayUpdates.refresh(data, force, () -> runOnUiThread(() -> {
            if (isFinishing() || isDestroyed()) return;
            AgendaWidget.refresh(this);
            if (page.equals("calendar") || page.equals("upcoming")) render();
        }));
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString("day",selected.toString());
        state.putString("page",page);
        state.putInt("mode",mode);
    }

    @Override public void onBackPressed() {
        if (page.startsWith("settings:")) { page="settings"; render(); }
        else if (!page.equals("calendar") && !page.equals("welcome")) { page="calendar"; render(); }
        else super.onBackPressed();
    }

    private int dp(float n) { return Math.round(n*getResources().getDisplayMetrics().density); }
    private String t(String key) { return UiWords.get(data.locale(),key); }
    private String date(LocalDate day,String format) { return day.format(DateTimeFormatter.ofPattern(format,data.locale())); }

    private LinearLayout column() {
        LinearLayout layout=new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private LinearLayout row() {
        LinearLayout layout=new LinearLayout(this);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        return layout;
    }

    private TextView label(String text,int size,int color,boolean bold) {
        TextView v=new TextView(this);
        v.setText(text);
        v.setTextSize(size);
        v.setTextColor(color);
        v.setGravity(Gravity.CENTER_VERTICAL);
        v.setIncludeFontPadding(false);
        if (bold) v.setTypeface(Typeface.create("sans-serif-medium",0));
        return v;
    }

    private void add(LinearLayout parent,View view,int top) {
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,-2);
        params.topMargin=dp(top);
        parent.addView(view,params);
    }

    private void weight(LinearLayout parent,View view,int gap) {
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(0,-2,1);
        params.setMarginStart(dp(gap));
        parent.addView(view,params);
    }

    private GradientDrawable glass(boolean selected,int radius) {
        GradientDrawable shape=new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            selected?new int[]{accent,0xffe6ddff}:new int[]{0x37d6dfff,0x176e87cd,0x267e8bd2});
        shape.setCornerRadius(dp(radius));
        shape.setStroke(dp(1),selected?0xcaffffff:0x48d2d8ff);
        return shape;
    }

    private GradientDrawable selectedDateGlass(int radius) {
        int tint = accent & 0x00ffffff;
        GradientDrawable shape = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            new int[]{0x72ffffff, 0x43ffffff, 0x20ffffff, tint | 0x45000000, tint | 0x70000000});

        shape.setCornerRadius(dp(radius));
        shape.setStroke(dp(1), 0xb5ecf2ff);
        return shape;
    }

    private TextView pill(String text,boolean active,Runnable action) {
        TextView v=label(text,14,active?0xff1e2240:INK,true);
        v.setGravity(Gravity.CENTER);
        v.setMinHeight(dp(44));
        v.setPadding(dp(7),dp(3),dp(7),dp(3));
        v.setBackground(glass(active,24));
        v.setOnClickListener(view->action.run());
        v.setFocusable(true);
        return v;
    }

    private void palette() {
        accent=0xffb9c7ff;
        halo=0xff5052a4;
        LocalDate today=LocalDate.now();
        for (CalendarData.Holiday holiday:data.holidays(today.getYear()).getOrDefault(today,Collections.emptyList())) {
            switch(holiday.theme) {
                case "diwali": case "halloween": accent=0xffffc98c; halo=0xff99462d; return;
                case "holi": case "sakura": accent=0xffffb4df; halo=0xff943b8b; return;
                case "onam": case "harvest": accent=0xffffdf9f; halo=0xff6b702c; return;
                case "eid": accent=0xffa3f2d0; halo=0xff237262; return;
                case "bathukamma": accent=0xffffb9dd; halo=0xff8b5379; return;
                case "bonalu": accent=0xffffc8a1; halo=0xff974145; return;
                case "durga": accent=0xffffb9a8; halo=0xff963e46; return;
                case "rath": accent=0xffffbf94; halo=0xff9d5935; return;
                case "bihu": accent=0xffd8eca2; halo=0xff486c38; return;
                case "moon": accent=0xffe7d6ff; halo=0xff54548e; return;
                case "lunar": accent=0xffffb4a8; halo=0xff9a3650; return;
                case "winter": accent=0xffb4e9ff; halo=0xff246785; return;
                case "india": accent=0xffffd5a1; halo=0xff426c54; return;
                default: break;
            }
        }
    }

    private void render() {
        lastRenderedZone = ZoneId.systemDefault();
        LocalDate start=selected, end=selected;
        if (mode==1) {
            start=selected.minusDays(selected.getDayOfWeek().getValue()%7);
            end=start.plusDays(6);
        } else if (mode==2) {
            start=selected.withDayOfMonth(1);
            end=start.plusMonths(1).minusDays(1);
        } else if (mode==3) {
            start=selected.withDayOfYear(1);
            end=start.plusYears(1).minusDays(1);
        }
        holidays=new HashMap<>(data.displayedHolidays(start.getYear()));
        if (start.getYear()!=end.getYear()) holidays.putAll(data.displayedHolidays(end.getYear()));
        linked=page.equals("calendar")?data.linked(start,end):Collections.emptyMap();
        entries=data.entries();
        tasks=new Organizer(data).tasks();
        entries.removeIf(entry -> !data.visible(entry));
        entries.sort(Comparator.comparing((CalendarData.Entry item)->!item.allDay).thenComparing(item->item.time));
        palette();

        FrameLayout root=new FrameLayout(this);
        root.addView(new View(this) {
            final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas canvas) {
                float w=getWidth(), h=getHeight();
                if (w==0) return;
                paint.setShader(new LinearGradient(0,0,w,h,new int[]{0xff151930,0xff202745,0xff10172b},null,Shader.TileMode.CLAMP));
                canvas.drawRect(0,0,w,h,paint);
                orb(canvas,w*.86f,h*.15f,w*.83f,halo);
                orb(canvas,w*.10f,h*.63f,w*.85f,0xff393d7c);
                orb(canvas,w*.93f,h*.98f,w*.84f,0xff25526b);
            }
            void orb(Canvas c,float x,float y,float radius,int color) {
                paint.setShader(new RadialGradient(x,y,radius,color,color&0xffffff,Shader.TileMode.CLAMP));
                c.drawCircle(x,y,radius,paint);
            }
        },new FrameLayout.LayoutParams(-1,-1));
        ScrollView scroll=new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setFillViewport(true);
        root.addView(scroll,new FrameLayout.LayoutParams(-1,-1));
        body=column();
        scroll.addView(body);
        root.setOnApplyWindowInsetsListener((view,insets)->{
            android.graphics.Insets safe=android.os.Build.VERSION.SDK_INT>=30
                ?insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout())
                :android.graphics.Insets.of(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),
                    insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());
            body.setPadding(dp(17)+safe.left,dp(13)+safe.top,dp(17)+safe.right,dp(18)+safe.bottom);
            return insets;
        });
        setContentView(root);
        if (page.equals("welcome")) welcome();
        else if (page.equals("settings")) settings();
        else if (page.startsWith("settings:")) settingsSection(page.substring(9));
        else if (page.equals("search")) searchPage();
        else if (page.equals("upcoming")) upcoming();
        else if (page.equals("tasks")) taskPage();
        else calendar(start);
    }

    private String welcomeRegion="IN";

    private void welcome() {
        ImageView image=new ImageView(this);
        image.setImageResource(R.drawable.calendar_icon);
        body.addView(image,dp(65),dp(65));
        add(body,label("Pixel Calender",35,INK,true),12);
        add(body,label(t("Choose your location"),23,INK,true),25);
        add(body,label(t("Choose a calendar to see local holidays and festivals."),15,MUTED,false),8);
        List<TextView> regionButtons = new ArrayList<>();
        for (int i = 0; i < CalendarData.REGIONS.length; i += 2) {
            LinearLayout line = row();
            for (int j = i; j < Math.min(i + 2, CalendarData.REGIONS.length); j++) {
                String code = CalendarData.CODES[j];
                TextView option = pill(CalendarData.REGIONS[j], code.equals(welcomeRegion), () -> {
                    welcomeRegion = code;
                    for (int index = 0; index < regionButtons.size(); index++) {
                        updatePillSelection(regionButtons.get(index), CalendarData.CODES[index].equals(code));
                    }
                });
                option.setSelected(code.equals(welcomeRegion));
                regionButtons.add(option);
                weight(line, option, j == i ? 0 : 7);
            }
            add(body, line, 8);
        }
        add(body,pill(t("Continue"),true,()->{
            data.prefs.edit().putString("region",welcomeRegion).apply();
            page="calendar";
            render();
            if (!notifications()) notificationPrompt();
        }),14);
        add(body,pill(t("Language")+"  \u00b7  "+language(),false,this::chooseLanguage),8);
    }

    private void calendar(LocalDate start) {
        LinearLayout heading=row(), title=column();
        add(title,label("Pixel Calender",26,INK,true),0);
        add(title,label(data.region(),13,MUTED,false),5);
        weight(heading,title,0);
        heading.addView(pill(t("Today"),false,()->{selected=LocalDate.now();render();}));
        TextView gear=pill("\u2699",false,()->{page="settings";render();});
        gear.setTextSize(21);
        gear.setContentDescription(t("Settings"));
        LinearLayout.LayoutParams gearSize=new LinearLayout.LayoutParams(dp(45),dp(44));
        gearSize.setMarginStart(dp(7));
        heading.addView(gear,gearSize);
        add(body,heading,2);

        LinearLayout tabs=row();
        for (int i=0;i<VIEWS.length;i++) {
            final int index=i;
            TextView tab=pill(t(VIEWS[i]),mode==i,()->{mode=index;render();});
            tab.setSelected(mode==i);
            weight(tabs,tab,i==0?0:6);
        }
        add(body,tabs,17);
        LinearLayout tools = row();
        weight(tools, pill(t("Search"), false, () -> { page = "search"; render(); }), 0);
        weight(tools, pill(t("Upcoming"), false, () -> { page = "upcoming"; render(); }), 6);
        weight(tools, pill(t("Tasks"), false, () -> { page = "tasks"; render(); }), 6);
        add(body, tools, 8);
        LinearLayout board=mode==2?new SwipeMonth():column(), period=row();
        board.setBackground(glass(false,30));
        board.setPadding(dp(10),dp(10),dp(10),dp(12));
        TextView back=pill("\u2039",false,()->navigate(-1)), next=pill("\u203a",false,()->navigate(1));
        back.setContentDescription(t("Previous"));
        next.setContentDescription(t("Next"));
        period.addView(back,dp(44),dp(44));
        String caption=mode==3?date(selected,"yyyy"):mode==0?date(selected,selected.getYear()==LocalDate.now().getYear()?"EEE, MMM d":"EEE, MMM d, yyyy"):mode==1
            ?date(start,"MMM d")+" \u2013 "+date(start.plusDays(6),"MMM d"):date(selected,"LLLL yyyy");
        TextView month=pill(caption,false,this::chooseYear);
        month.setTextSize(19);
        month.setContentDescription(caption + ", " + t("Go to year"));
        LinearLayout.LayoutParams captionParams = new LinearLayout.LayoutParams(0, -2, 1);
        captionParams.setMarginStart(dp(6));
        captionParams.setMarginEnd(dp(6));
        period.addView(month, captionParams);
        period.addView(next,dp(44),dp(44));
        add(board,period,0);
        if (mode==1) grid(board,start,1,selected,false);
        if (mode==2) monthGrid(board,start,false);
        if (mode==3) yearGrid(board);
        if (mode == 0) {
            String weather = DayExtras.weather(data, selected);
            String moon = data.shown("Moon phases") ? DayExtras.moon(selected) + " " + t(DayExtras.moonName(selected)) : "";
            String details = String.join("  \u00b7  ", Arrays.asList(weather, moon).stream().filter(value -> !value.isEmpty()).toArray(String[]::new));
            if (!details.isEmpty()) {
                TextView info = label(details, 14, MUTED, true);
                info.setGravity(Gravity.CENTER);
                add(board, info, 9);
            }
        }
        add(body,board,14);
        String countdown = DayExtras.countdown(data, LocalDate.now());
        if (!countdown.isEmpty()) add(body, pill(countdown, false, () -> jump(LocalDate.parse(data.prefs.getString("countdownDate", selected.toString())))), 8);

        LinearLayout bar=row();
        weight(bar,label(mode<=1?t("Agenda"):date(selected,"EEEE, MMM d"),19,INK,true),0);
        bar.addView(pill("\uff0b "+t("Add event"),true,this::newEventMenu));
        add(body,bar,16);
        if (mode==1) {
            for (int i=0;i<7;i++) {
                LocalDate day=start.plusDays(i);
                if (day.equals(selected)||hasItems(day)) {
                    add(body,label(date(day,"EEE, MMM d"),14,accent,true),10);
                    agenda(day, true);
                }
            }
        } else agenda(selected, mode == 0);
    }

    private final class SwipeMonth extends LinearLayout {
        private final int touchSlop = ViewConfiguration.get(MainActivity.this).getScaledTouchSlop();
        private float startX;
        private float startY;
        private boolean horizontal;

        SwipeMonth() {
            super(MainActivity.this);
            setOrientation(VERTICAL);
        }

        @Override public boolean onInterceptTouchEvent(MotionEvent event) {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                startX = event.getX();
                startY = event.getY();
                horizontal = false;
            } else if (event.getActionMasked() == MotionEvent.ACTION_MOVE && isHorizontal(event)) {
                horizontal = true;
                getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            }
            return super.onInterceptTouchEvent(event);
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (!horizontal && isHorizontal(event)) {
                        horizontal = true;
                        getParent().requestDisallowInterceptTouchEvent(true);
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    float distance = event.getX() - startX;
                    boolean changeMonth = horizontal && Math.abs(distance) >= dp(48);
                    releaseGesture();
                    if (changeMonth) navigate(distance < 0 ? 1 : -1);
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    releaseGesture();
                    return true;
                default:
                    return super.onTouchEvent(event);
            }
        }

        private boolean isHorizontal(MotionEvent event) {
            float dx = Math.abs(event.getX() - startX);
            float dy = Math.abs(event.getY() - startY);
            return dx > touchSlop && dx > dy * 1.4f;
        }

        private void releaseGesture() {
            horizontal = false;
            getParent().requestDisallowInterceptTouchEvent(false);
        }
    }

    private void chooseYear() {
        LinearLayout panel = column();
        panel.setPadding(dp(18), dp(12), dp(18), dp(8));
        EditText year = new EditText(this);
        year.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        year.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(4)});
        year.setText(String.format(data.locale(), "%d", selected.getYear()));
        year.setSelectAllOnFocus(true);
        year.setContentDescription(t("Year"));
        year.setTextColor(INK);
        year.setTextSize(27);
        year.setGravity(Gravity.CENTER);
        year.setMinHeight(dp(58));
        year.setBackground(glass(false, 22));
        year.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_GO);
        add(panel, year, 0);

        AlertDialog dialog = glassDialog().setTitle(t("Go to year")).setView(panel)
            .setNegativeButton(t("Cancel"), null).setPositiveButton(t("Go"), null).create();
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        year.requestFocus();
        dialog.show();
        Runnable jump = () -> {
            int target = readNumber(year);
            if (target < 1 || target > 9999) {
                year.setError("1–9999");
                return;
            }
            selected = selected.withYear(target);
            dialog.dismiss();
            render();
        };
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> jump.run());
        year.setOnEditorActionListener((view, action, event) -> {
            if (action != android.view.inputmethod.EditorInfo.IME_ACTION_GO) return false;
            jump.run();
            return true;
        });
    }

    private void navigate(int n) {
        LocalDate next;
        switch (mode) {
            case 0: next=selected.plusDays(n); break;
            case 1: next=selected.plusWeeks(n); break;
            case 2: next=selected.plusMonths(n); break;
            default: next=selected.plusYears(n);
        }
        if (next.getYear() >= 1 && next.getYear() <= 9999) {
            selected = next;
            render();
        }
    }

    private void monthGrid(LinearLayout panel,LocalDate month,boolean tiny) {
        int leading=month.getDayOfWeek().getValue()%7;
        grid(panel,month.minusDays(leading),tiny?6:(leading+month.lengthOfMonth()+6)/7,month,tiny);
    }

    private void grid(LinearLayout panel,LocalDate start,int weeks,LocalDate month,boolean tiny) {
        LinearLayout headings=row();
        for (int i=0;i<7;i++) {
            TextView name=label(date(start.plusDays(i),tiny?"EEEEE":"EEE"),tiny?8:11,MUTED,true);
            name.setGravity(Gravity.CENTER);
            weight(headings,name,0);
        }
        add(panel,headings,tiny?4:13);
        for (int week=0;week<weeks;week++) {
            LinearLayout line=row();
            for (int i=0;i<7;i++) {
                LocalDate day=start.plusDays(week*7L+i);
                boolean current=mode==1||month.getMonth()==day.getMonth();
                LinearLayout cell=column();
                cell.setGravity(Gravity.CENTER);
                boolean active=day.equals(selected);
                if (active) cell.setBackground(selectedDateGlass(tiny ? 8 : 19));
                else if (day.equals(LocalDate.now())) cell.setBackground(glass(false, tiny ? 8 : 19));
                TextView number=label(tiny&&!current?"":String.valueOf(day.getDayOfMonth()),tiny?9:15,
                    active||current?INK:0xffa1accd,true);
                number.setGravity(Gravity.CENTER);
                cell.addView(number,-1,dp(tiny?12:22));
                View dot=new View(this);
                if ((!tiny||current)&&hasItems(day)) {
                    GradientDrawable mark=new GradientDrawable();
                    mark.setShape(GradientDrawable.OVAL);
                    mark.setColor(holidays.containsKey(day)?0xffffcc98:accent);
                    dot.setBackground(mark);
                }
                cell.addView(dot,dp(tiny?2:4),dp(tiny?2:4));
                String conditions = !tiny && mode == 1 ? DayExtras.weather(data, day) : "";
                String moon = !tiny && data.shown("Moon phases") ? DayExtras.moon(day) : "";
                for (String value : new String[]{conditions, moon}) if (!value.isEmpty()) {
                    TextView chip = label(value, 9, MUTED, false);
                    chip.setGravity(Gravity.CENTER);
                    cell.addView(chip, -1, dp(13));
                }
                int extra = mode == 1 && data.prefs.getBoolean("weatherEnabled", false) ? 13 : 0;
                if (!moon.isEmpty()) extra += 13;
                LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(0,dp(tiny?15:41+extra),1);
                if (!tiny) { params.leftMargin=dp(1); params.rightMargin=dp(1); }
                line.addView(cell,params);
                if (!tiny||current) {
                    cell.setContentDescription(date(day,"EEEE, MMMM d, yyyy"));
                    cell.setSelected(active);
                    cell.setFocusable(true);
                    cell.setOnClickListener(v -> {
                        if (day.getYear() < 1 || day.getYear() > 9999) return;
                        selected = day;
                        if (tiny) mode = 2;
                        render();
                    });
                }
            }
            add(panel,line,tiny?0:2);
        }
    }

    private void yearGrid(LinearLayout board) {
        for (int start=1;start<=12;start+=2) {
            LinearLayout line=row();
            for (int i=start;i<start+2;i++) {
                LocalDate first=LocalDate.of(selected.getYear(),i,1);
                LinearLayout tile=column();
                tile.setPadding(dp(5),dp(8),dp(5),dp(5));
                tile.setBackground(glass(false,18));
                TextView name=label(date(first,"LLLL"),13,accent,true);
                name.setOnClickListener(v->{selected=first;mode=2;render();});
                add(tile,name,0);
                monthGrid(tile,first,true);
                weight(line,tile,i==start?0:7);
            }
            add(board,line,7);
        }
    }

    private boolean hasItems(LocalDate day) {
        if (holidays.containsKey(day)||linked.containsKey(day)) return true;
        if (tasks.stream().anyMatch(task -> day.equals(task.due) && !task.done)) return true;
        for (CalendarData.Entry entry:entries) if(entry.covers(day)) return true;
        return false;
    }

    private void item(String mark,String title,String subtitle,Runnable action) {
        item(mark, title, subtitle, action, accent);
    }

    private void item(String mark,String title,String subtitle,Runnable action,int color) {
        LinearLayout line=row(), text=column();
        line.setBackground(glass(false,23));
        line.setPadding(dp(10),dp(9),dp(12),dp(9));
        TextView icon=label(mark,19,color,true);
        icon.setGravity(Gravity.CENTER);
        icon.setBackground(glass(false,18));
        line.addView(icon,dp(38),dp(38));
        add(text,label(title,16,INK,true),0);
        if (!subtitle.isEmpty()) add(text,label(subtitle,12,MUTED,false),4);
        weight(line,text,10);
        if (action!=null) {
            line.addView(label("\u203a",23,MUTED,false));
            line.setOnClickListener(v->action.run());
            line.setFocusable(true);
        }
        add(body,line,7);
    }

    private static final class TimeBlock {
        final CalendarData.Entry entry;
        final int start;
        final int end;
        int lane;
        TimeBlock(CalendarData.Entry entry, int start, int end) {
            this.entry = entry;
            this.start = start;
            this.end = end;
        }
    }

    private void timeline(LocalDate day) {
        List<TimeBlock> blocks = new ArrayList<>();
        LocalDateTime startOfDay = day.atStartOfDay();
        for (CalendarData.Entry entry : entries) {
            if (entry.allDay || !entry.covers(day)) continue;
            for (LocalDate occurrence : entry.occurrencesOn(day)) {
                long start = java.time.temporal.ChronoUnit.MINUTES.between(startOfDay, entry.displayStart(occurrence));
                long end = Math.max(start + 30, java.time.temporal.ChronoUnit.MINUTES.between(startOfDay, entry.displayEnd(occurrence)));
                if (end > 0 && start < 1440) blocks.add(new TimeBlock(entry, (int)Math.max(0,start), (int)Math.min(1440,end)));
            }
        }
        if (blocks.isEmpty()) return;
        blocks.sort(Comparator.comparingInt(block -> block.start));
        List<Integer> lanes = new ArrayList<>();
        for (TimeBlock block : blocks) {
            int lane = 0;
            while (lane < lanes.size() && lanes.get(lane) > block.start) lane++;
            block.lane = lane;
            if (lane == lanes.size()) lanes.add(block.end);
            else lanes.set(lane, block.end);
        }

        int first = (blocks.get(0).start / 60) * 60;
        int last = ((blocks.stream().mapToInt(block -> block.end).max().orElse(first + 60) + 59) / 60) * 60;
        int laneCount = lanes.size();
        int hourHeight = dp(49);
        FrameLayout track = new FrameLayout(this);
        track.setBackground(glass(false, 21));
        LinearLayout times = column();
        for (int minute = first; minute < last; minute += 60) {
            LinearLayout line = row();
            line.setGravity(Gravity.TOP);
            TextView time = label(data.time(LocalTime.of(minute / 60, 0)), 10, MUTED, false);
            time.setGravity(Gravity.TOP);
            time.setPadding(dp(8), dp(5), 0, 0);
            line.addView(time, dp(66), -1);
            View rule = new View(this);
            rule.setBackgroundColor(0x35aebeff);
            LinearLayout.LayoutParams ruleParams = new LinearLayout.LayoutParams(0, dp(1), 1);
            ruleParams.topMargin = dp(2);
            line.addView(rule, ruleParams);
            times.addView(line, -1, hourHeight);
        }
        track.addView(times, new FrameLayout.LayoutParams(-1, -1));
        View.OnLayoutChangeListener place = (view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            if (right - left == oldRight - oldLeft) return;
            int columnWidth = Math.max(1, (right - left - dp(72)) / laneCount);
            for (int i = 0; i < blocks.size(); i++) {
                TimeBlock block = blocks.get(i);
                View card = track.getChildAt(i + 1);
                FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) card.getLayoutParams();
                params.width = Math.max(1, columnWidth - dp(3));
                params.leftMargin = dp(67) + columnWidth * block.lane;
                card.setLayoutParams(params);
            }
        };
        for (TimeBlock block : blocks) {
            TextView card = label(block.entry.title, 12, INK, true);
            card.setMaxLines(2);
            card.setPadding(dp(6), 0, dp(5), 0);
            GradientDrawable background = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xee455583, 0xf12c3a65});
            background.setCornerRadius(dp(13));
            background.setStroke(dp(1), CalendarData.CALENDAR_COLORS[block.entry.calendar]);
            card.setBackground(background);
            card.setContentDescription(block.entry.title + ", " + eventTime(block.entry, day));
            card.setOnClickListener(view -> eventActions(block.entry, day));
            card.setFocusable(true);
            int height = Math.max(dp(22), (block.end - block.start) * hourHeight / 60 - dp(2));
            FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(1, height);
            params.topMargin = (block.start - first) * hourHeight / 60;
            track.addView(card, params);
        }
        track.addOnLayoutChangeListener(place);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, (last - first) * hourHeight / 60);
        params.topMargin = dp(7);
        body.addView(track, params);
    }

    private void agenda(LocalDate day) { agenda(day, false); }

    private void agenda(LocalDate day, boolean showTimeline) {
        for (CalendarData.Holiday holiday:holidays.getOrDefault(day,Collections.emptyList())) {
            item("\u2726", t(holiday.name), t(holiday.festival() ? "Festival" : "Holiday"), () ->
                glassDialog().setTitle(t(holiday.name)).setMessage(date(day,"EEEE, MMMM d, yyyy"))
                    .setNeutralButton(t("Pin countdown"), (dialog, choice) -> editCountdown(t(holiday.name), day))
                    .setPositiveButton(android.R.string.ok, null).show());
        }
        if (showTimeline) timeline(day);
        for (Organizer.Task task : tasks) if (day.equals(task.due) && !task.done) taskRow(task);
        for (CalendarData.Entry entry:entries) if (entry.covers(day) && (!showTimeline || entry.allDay)) {
            String meta = eventTime(entry, day) + "  \u00b7  " + t(CalendarData.CALENDARS[entry.calendar]);
            if (!entry.location.isEmpty()) meta += "  \u00b7  " + entry.location;
            if (!entry.link.isEmpty()) meta += "  \u00b7  " + t("Meeting link");
            if (entry.allDay&&entry.reminder) meta+="  \u00b7  "+data.time(entry.time);
            if (entry.reminder) meta+="  \u00b7  "+t("Reminder");
            if (entry.repeat>0) meta+="  \u00b7  "+t(CalendarData.REPEAT[entry.repeat]);
            if (entry.birthday) meta = t("Birthday") + "  \u00b7  " + meta;
            item(entry.birthday ? "\u2726" : entry.reminder ? "\u25f7" : "\u25c7", entry.title, meta, () -> eventActions(entry, day),
                CalendarData.CALENDAR_COLORS[entry.calendar]);
        }
        for (CalendarData.LinkedItem linkedItem:linked.getOrDefault(day,Collections.emptyList())) {
            String title=linkedItem.title==null?t("Calendar"):linkedItem.title;
            String meta=linkedItem.birthday?t("Birthday"):(linkedItem.source.isEmpty() ? t("Google Calendar") : linkedItem.source)+"  \u00b7  "+(linkedItem.time==null?t("All day"):data.time(linkedItem.time));
            if (linkedItem.birthday) {
                boolean saved = entries.stream().anyMatch(entry -> entry.birthday && entry.occurs(day) && entry.title.equalsIgnoreCase(title));
                if (!saved) item("\u2726", title, meta, () -> editor(null, title, day));
            } else item("\u25c7", title, meta, linkedItem.eventId < 0 ? () -> detail(title, meta, day) : () -> googleEvent(linkedItem.eventId, day));
        }
        if (!hasItems(day)) item("\u25cb",t("Nothing scheduled"),"",null);
    }

    private void subheading(String title) {
        LinearLayout header = row();
        TextView back = pill("\u2039", false, () -> { page = "calendar"; render(); });
        back.setContentDescription(t("Back"));
        header.addView(back, dp(44), dp(44));
        weight(header, label(t(title), 27, INK, true), 12);
        add(body, header, 4);
    }

    private void jump(LocalDate date) {
        selected = date;
        mode = 0;
        page = "calendar";
        render();
    }

    private String eventTime(CalendarData.Entry entry, LocalDate day) {
        if (entry.allDay) return t("All day");
        LocalDate occurrence = occurrenceFor(entry, day);
        LocalDateTime begins = entry.displayStart(occurrence);
        if (!begins.toLocalDate().equals(day)) return t("Continues");
        String local = data.time(begins.toLocalTime());
        if (entry.duration > 0) {
            LocalDateTime end = entry.displayEnd(occurrence);
            local += " \u2013 " + (end.toLocalDate().equals(day) ? "" : date(end.toLocalDate(), "MMM d") + " ") + data.time(end.toLocalTime());
        }
        if (!entry.zoneId.isEmpty() && !entry.zone().equals(ZoneId.systemDefault())) local += "  \u00b7  " + data.time(entry.time) + " " + entry.zoneId;
        return local;
    }

    private void upcoming() {
        subheading("Upcoming");
        LocalDate start = LocalDate.now();
        LocalDate end = start.plusDays(29);
        holidays = new HashMap<>(data.displayedHolidays(start.getYear()));
        if (end.getYear() != start.getYear()) holidays.putAll(data.displayedHolidays(end.getYear()));
        linked = data.linked(start, end);
        List<Organizer.Task> overdue = new ArrayList<>();
        for (Organizer.Task task : tasks) if (!task.done && task.due != null && task.due.isBefore(start)) overdue.add(task);
        if (!overdue.isEmpty()) {
            add(body, label(t("Overdue"), 14, MUTED, false), 13);
            for (Organizer.Task task : overdue) taskRow(task);
        }
        add(body, label(t("Next 30 days"), 14, MUTED, false), 13);
        boolean found = false;
        for (LocalDate day = start; !day.isAfter(end); day = day.plusDays(1)) {
            if (!hasItems(day)) continue;
            found = true;
            LocalDate target = day;
            add(body, pill(date(day, "EEEE, MMM d"), false, () -> jump(target)), 13);
            agenda(day);
        }
        if (!found) item("\u25cb",t("Nothing scheduled"),"",null);
    }

    private static final class Hit {
        final LocalDate day;
        final String title;
        final String kind;
        Hit(LocalDate day, String title, String kind) {
            this.day = day;
            this.title = title;
            this.kind = kind;
        }
    }

    private void searchPage() {
        subheading("Search");
        EditText query = input("Find events, birthdays, or holidays", "", true);
        add(body, query, 12);
        LinearLayout results = column();
        add(body, results, 4);
        LocalDate today = LocalDate.now();
        int year = today.getYear();
        List<Hit> publicItems = new ArrayList<>();
        for (int target : new TreeSet<>(Arrays.asList(year - 1, year, year + 1, selected.getYear()))) {
            data.displayedHolidays(target).forEach((day, items) -> {
                for (CalendarData.Holiday holiday : items) publicItems.add(new Hit(day, t(holiday.name), "Holiday"));
            });
        }
        data.linked(today.minusYears(1), today.plusYears(1)).forEach((day, items) -> {
            for (CalendarData.LinkedItem linkedItem : items) {
                if (linkedItem.title != null) publicItems.add(new Hit(day, linkedItem.title, linkedItem.birthday ? "Birthday" : linkedItem.source.isEmpty() ? "Google Calendar" : linkedItem.source));
            }
        });
        query.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) {
                results.removeAllViews();
                String key = text.toString().trim().toLowerCase(Locale.ROOT);
                if (key.isEmpty()) return;
                boolean taskFound = false;
                for (Organizer.Task task : tasks) {
                    if (!task.title.toLowerCase(Locale.ROOT).contains(key)) continue;
                    taskFound = true;
                    add(results, pill(task.title + "  \u00b7  " + t("Tasks"), false, () -> taskEditor(task, task.due)), 6);
                }
                List<Hit> matches = new ArrayList<>();
                for (Hit hit : publicItems) if (hit.title.toLowerCase(Locale.ROOT).contains(key)) matches.add(hit);
                for (CalendarData.Entry entry : entries) {
                    String value = entry.title + " " + entry.note + " " + entry.location + " " + entry.link;
                    if (!value.toLowerCase(Locale.ROOT).contains(key)) continue;
                    LocalDate day = entry.repeat == 0 ? entry.day : entry.nextOccurrence(System.currentTimeMillis() - 86400000L, 0);
                    matches.add(new Hit(entry.displayStart(day == null ? entry.day : day).toLocalDate(), entry.title, entry.birthday ? "Birthday" : CalendarData.CALENDARS[entry.calendar]));
                }
                matches.sort(Comparator.comparingLong(hit -> Math.abs(java.time.temporal.ChronoUnit.DAYS.between(today, hit.day))));
                if (matches.isEmpty() && !taskFound) add(results, label(t("No results"),16,MUTED,false),10);
                for (Hit hit : matches.subList(0, Math.min(80, matches.size()))) {
                    add(results, pill(hit.title + "  \u00b7  " + date(hit.day,"MMM d, yyyy") + "  \u00b7  " + t(hit.kind),
                        false, () -> jump(hit.day)), 6);
                }
            }
            @Override public void afterTextChanged(android.text.Editable text) {}
        });
    }

    private void chooseCalendars() {
        int[] mask = {data.visibleMask()};
        boolean[] checked = new boolean[CalendarData.CALENDARS.length];
        String[] labels = new String[checked.length];
        for (int i = 0; i < checked.length; i++) {
            checked[i] = (mask[0] & (1 << i)) != 0;
            labels[i] = t(CalendarData.CALENDARS[i]);
        }
        glassDialog().setTitle(t("Calendars")).setMultiChoiceItems(labels, checked, (dialog, index, active) -> {
            if (active) mask[0] |= 1 << index;
            else mask[0] &= ~(1 << index);
        }).setNegativeButton(t("Cancel"), null).setPositiveButton(t("Save"), (dialog, which) -> {
            data.prefs.edit().putInt("calendarMask", mask[0]).apply();
            AgendaWidget.refresh(this);
            render();
        }).show();
    }

    private void chooseHolidayRegions() {
        Set<String> chosen = new HashSet<>(data.prefs.getStringSet("holidayRegions", Collections.emptySet()));
        boolean[] checked = new boolean[CalendarData.CODES.length];
        for (int i = 0; i < checked.length; i++) checked[i] = chosen.contains(CalendarData.CODES[i]);
        glassDialog().setTitle(t("Holiday calendars")).setMultiChoiceItems(CalendarData.REGIONS, checked, (dialog, index, enabled) -> {
            if (enabled) chosen.add(CalendarData.CODES[index]); else chosen.remove(CalendarData.CODES[index]);
        }).setNegativeButton(t("Cancel"), null).setPositiveButton(t("Save"), (dialog, which) -> {
            data.prefs.edit().putStringSet("holidayRegions", chosen).apply();
            refreshHolidays(false);
            AgendaWidget.refresh(this);
            render();
        }).show();
    }

    private void googleEvent(long eventId, LocalDate day) { syncEditor(eventId, day, null); }

    private void syncEditor(long eventId, LocalDate day, CalendarData.Entry local) {
        if (!data.allowed(Manifest.permission.READ_CALENDAR) || !data.allowed(Manifest.permission.WRITE_CALENDAR)) {
            glassDialog().setTitle(t("Edit Google Calendar"))
                .setMessage(t("Calendar access lets you save changes to a selected Google calendar on this device."))
                .setNegativeButton(t("Cancel"), null).setPositiveButton(t("Allow"), (dialog, which) -> {
                    afterCalendarPermission = () -> syncEditor(eventId, day, local);
                    requestPermissions(new String[]{Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR}, 35);
                }).show();
            return;
        }
        List<GoogleCalendar.Choice> calendars;
        GoogleCalendar.Event existing;
        try {
            calendars = GoogleCalendar.writable(getContentResolver());
            existing = eventId < 0 ? null : GoogleCalendar.load(getContentResolver(), eventId);
        } catch (RuntimeException error) {
            editorError("Unable to open Google Calendar.");
            return;
        }
        if (eventId >= 0 && (existing == null || existing.recurring ||
            calendars.stream().noneMatch(calendar -> calendar.id == existing.calendarId))) {
            openGoogleEditor(eventId, day, local);
            return;
        }
        if (calendars.isEmpty()) { editorError("No writable Google calendar was found on this device."); return; }

        LinearLayout fields = column();
        fields.setPadding(dp(16),dp(8),dp(16),dp(15));
        EditText title = input("Title", existing != null ? existing.title : local == null ? "" : local.title, true);
        EditText notes = input("Notes", existing != null ? existing.notes : local == null ? "" : local.note +
            (local.link.isEmpty() ? "" : "\n" + local.link), false);
        EditText location = input("Event location", existing != null ? existing.location : local == null ? "" : local.location, true);
        EditText guestEntry = input("Guest email addresses", "", true);
        guestEntry.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        boolean allDay = existing != null ? existing.allDay : local != null && local.allDay;
        ZoneId zone = existing != null ? existing.zone : allDay ? ZoneOffset.UTC : local != null ? local.zone() : ZoneId.systemDefault();
        LocalDateTime[] start = {existing != null ? existing.start : local != null ? local.start(day) : day.atTime(9,0)};
        LocalDateTime[] end = {existing != null ? existing.end : start[0].plusMinutes(local != null && local.duration > 0
            ? local.duration : allDay ? 1440 : 60)};
        int[] calendar = {0};
        for (int i = 0; i < calendars.size(); i++) if (existing != null && calendars.get(i).id == existing.calendarId) calendar[0] = i;
        TextView select = pill(calendars.get(calendar[0]).name, false, () -> {});
        if (existing == null) select.setOnClickListener(view -> glassDialog().setTitle(t("Google Calendar"))
            .setSingleChoiceItems(calendars.stream().map(item -> item.name).toArray(String[]::new), calendar[0], (dialog, index) -> {
                calendar[0] = index;
                select.setText(calendars.get(index).name);
                dialog.dismiss();
            }).show());
        else select.setClickable(false);
        add(fields, select, 0);
        add(fields, title, 5);
        add(fields, notes, 5);
        add(fields, location, 5);
        add(fields, googleDateButton("Start", start, allDay, false), 6);
        add(fields, googleDateButton("End", end, allDay, true), 6);
        add(fields, guestEntry, 6);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(fields);
        AlertDialog dialog = glassDialog().setTitle(t("Google Calendar")).setView(scroll)
            .setNegativeButton(t("Cancel"), null).setPositiveButton(t("Save"), null).create();
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            String name = title.getText().toString().trim();
            if (name.isEmpty()) { title.setError(t("Title")); return; }
            if (!end[0].isAfter(start[0])) { editorError("Choose an end after the start, within one year."); return; }
            Set<String> guests = new LinkedHashSet<>();
            for (String email : guestEntry.getText().toString().trim().split("[,;\\s]+")) {
                if (email.isEmpty()) continue;
                if (!android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()) { guestEntry.setError(t("Enter valid email addresses.")); return; }
                guests.add(email.toLowerCase(Locale.ROOT));
            }
            try {
                GoogleCalendar.save(getContentResolver(), eventId, new GoogleCalendar.Event(calendars.get(calendar[0]).id, name,
                    notes.getText().toString().trim(), location.getText().toString().trim(), allDay, false, zone, start[0], end[0]), guests);
                dialog.dismiss();
                AgendaWidget.refresh(this);
                jump(start[0].toLocalDate());
            } catch (Exception failed) { editorError("Unable to save to Google Calendar."); }
        });
    }

    private TextView googleDateButton(String caption, LocalDateTime[] value, boolean allDay, boolean end) {
        TextView button = pill("", false, () -> {});
        Runnable update = () -> {
            LocalDateTime shown = allDay && end ? value[0].minusDays(1) : value[0];
            button.setText(t(caption) + "  \u00b7  " + date(shown.toLocalDate(), "MMM d, yyyy") +
                (allDay ? "" : "  " + data.time(shown.toLocalTime())));
        };
        button.setOnClickListener(view -> chooseDate(allDay && end ? value[0].toLocalDate().minusDays(1) : value[0].toLocalDate(), day -> {
            if (allDay) {
                value[0] = (end ? day.plusDays(1) : day).atStartOfDay();
                update.run();
            } else pickTime(value[0].toLocalTime(), time -> {
                value[0] = day.atTime(time);
                update.run();
            });
        }));
        update.run();
        return button;
    }

    private void openGoogleEditor(long eventId, LocalDate day, CalendarData.Entry entry) {
        android.net.Uri events = android.provider.CalendarContract.Events.CONTENT_URI;
        Intent intent;
        if (eventId >= 0) intent = new Intent(Intent.ACTION_EDIT, ContentUris.withAppendedId(events, eventId));
        else {
            boolean allDay = entry != null && entry.allDay;
            ZoneId zone = allDay ? ZoneOffset.UTC : ZoneId.systemDefault();
            LocalDateTime startAt = entry == null ? day.atTime(9,0) : entry.start(day);
            long start = startAt.atZone(zone).toInstant().toEpochMilli();
            long duration = entry != null && entry.duration > 0 ? entry.duration : allDay ? 1440 : 60;
            long end = startAt.plusMinutes(duration).atZone(zone).toInstant().toEpochMilli();
            intent = new Intent(Intent.ACTION_INSERT, events)
                .putExtra(android.provider.CalendarContract.EXTRA_EVENT_BEGIN_TIME, start)
                .putExtra(android.provider.CalendarContract.EXTRA_EVENT_END_TIME, end)
                .putExtra(android.provider.CalendarContract.EXTRA_EVENT_ALL_DAY, allDay);
            if (entry != null) intent.putExtra(android.provider.CalendarContract.Events.TITLE, entry.title)
                .putExtra(android.provider.CalendarContract.Events.DESCRIPTION, entry.note + (entry.link.isEmpty() ? "" : "\n" + entry.link))
                .putExtra(android.provider.CalendarContract.Events.EVENT_LOCATION, entry.location);
        }
        try { startActivityForResult(intent, 34); }
        catch (ActivityNotFoundException missing) {
            Toast.makeText(this, t("Install a calendar app to edit synced events."), Toast.LENGTH_LONG).show();
        }
    }

    private void fileMenu() {
        String[] choices = {"Import calendar (.ics)", "Export calendar (.ics)", "Back up Pixel Calender", "Restore Pixel Calender"};
        glassDialog().setTitle(t("Calendar files")).setItems(Arrays.stream(choices).map(this::t).toArray(String[]::new), (dialog, index) -> {
            boolean write = index == 1 || index == 2;
            Intent intent = new Intent(write ? Intent.ACTION_CREATE_DOCUMENT : Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType(index < 2 ? "text/calendar" : "application/json");
            if (!write) intent.setType("*/*");
            if (write) intent.putExtra(Intent.EXTRA_TITLE, index == 1 ? "Pixel-Calender.ics" : "Pixel-Calender-backup.json");
            startActivityForResult(intent, 40 + index);
        }).setNegativeButton(t("Cancel"), null).show();
    }

    @Override protected void onActivityResult(int request, int result, Intent intent) {
        super.onActivityResult(request, result, intent);
        if (request == 66) {
            if (result == RESULT_OK && intent != null && intent.getData() != null) {
                if (DayExtras.savePhoto(this, intent.getData())) { AgendaWidget.refresh(this); render(); } else saveError();
            }
            return;
        }
        if (request == 34) { AgendaWidget.refresh(this); render(); return; }
        if (request < 40 || request > 43 || result != RESULT_OK || intent == null || intent.getData() == null) return;
        android.net.Uri file = intent.getData();
        if (request == 43) {
            glassDialog().setTitle(t("Restore Pixel Calender")).setMessage(t("Restore replaces your local events and settings."))
                .setNegativeButton(t("Cancel"), null).setPositiveButton(t("Restore"), (dialog, which) -> calendarFile(request, file)).show();
        } else calendarFile(request, file);
    }

    private void calendarFile(int request, android.net.Uri file) {
        try {
            String message = t("File saved");
            if (request == 41 || request == 42) {
                byte[] contents = request == 41 ? CalendarFile.exportEvents(data.entries()) : CalendarFile.backup(data);
                try (java.io.OutputStream output = getContentResolver().openOutputStream(file, "wt")) {
                    if (output == null) throw new java.io.IOException();
                    output.write(contents);
                }
            } else {
                String contents;
                try (java.io.InputStream input = getContentResolver().openInputStream(file)) { contents = CalendarFile.read(input); }
                if (request == 43) {
                    if (!CalendarFile.restore(data, contents)) throw new java.io.IOException();
                    message = t("Backup restored");
                    if (data.prefs.getBoolean("weatherEnabled", false)) refreshWeather(data.prefs.getString("weatherCity", ""), false);
                } else {
                    CalendarFile.ImportResult imported = CalendarFile.importEvents(contents);
                    if (imported.entries.isEmpty() && imported.skipped == 0) throw new java.io.IOException();
                    Set<String> existing = new HashSet<>();
                    for (CalendarData.Entry entry : data.entries()) existing.add(entry.id);
                    imported.entries.removeIf(entry -> !existing.add(entry.id));
                    if (!data.change(imported.entries, Collections.emptySet())) throw new java.io.IOException();
                    message = t("Imported") + " " + imported.entries.size() + "  \u00b7  " + t("Unsupported") + " " + imported.skipped;
                }
                render();
            }
            Toast.makeText(this, message, Toast.LENGTH_LONG).show();
        } catch (Exception error) {
            Toast.makeText(this, t("Unable to read or write this calendar file."), Toast.LENGTH_LONG).show();
        }
    }

    private void detail(String title,String meta,LocalDate day) {
        glassDialog().setTitle(title).setMessage(meta+"\n"+date(day,"EEEE, MMMM d, yyyy"))
            .setPositiveButton(android.R.string.ok,null).show();
    }

    private String language() {
        return CalendarData.LANGS[Arrays.asList(CalendarData.TAGS).indexOf(data.locale().getLanguage())];
    }

    private void chooseLanguage() {
        glassDialog().setTitle(t("Language")).setSingleChoiceItems(CalendarData.LANGS,
            Arrays.asList(CalendarData.TAGS).indexOf(data.locale().getLanguage()),(dialog,index)->{
                data.prefs.edit().putString("language",CalendarData.TAGS[index]).apply();
                AgendaWidget.refresh(this);
                dialog.dismiss();
                render();
            }).setNegativeButton(t("Cancel"),null).show();
    }

    private void openSettingsPage(String section) {
        page = "settings:" + section;
        render();
    }

    private void settingsHeader(String title, boolean root) {
        LinearLayout header = row();
        TextView back = pill("\u2039", false, () -> {
            page = root ? "calendar" : "settings";
            render();
        });
        back.setContentDescription(t("Back"));
        header.addView(back, dp(44), dp(44));
        weight(header, label(t(title), 27, INK, true), 12);
        add(body, header, 4);
    }

    private void settings() {
        settingsHeader("Settings", true);
        item("\u25a6", t("Calendar and display"), t("Region, language, calendars, and visibility"),
            () -> openSettingsPage("Calendar and display"));
        item("\u2600", t("Weather and countdown"), t("Forecast location and pinned date"),
            () -> openSettingsPage("Weather and countdown"));
        item("\u25a3", t("Add widget"), t("Live previews and background"),
            () -> openSettingsPage("Add widget"));
        item("\u21c4", t("Accounts and data"), t("Notifications, connected accounts, and backups"),
            () -> openSettingsPage("Accounts and data"));
    }

    private void settingsSection(String section) {
        settingsHeader(section, false);
        if (section.equals("Add widget")) {
            widgets();
        } else if (section.equals("Calendar and display")) {
            item("\u2316",t("Location"),data.region(),()->glassDialog().setTitle(t("Location"))
                .setSingleChoiceItems(CalendarData.REGIONS,Arrays.asList(CalendarData.CODES).indexOf(data.code()),(dialog,index)->{
                    data.prefs.edit().putString("region",CalendarData.CODES[index]).apply();
                    refreshHolidays(false);
                    AgendaWidget.refresh(this);
                    dialog.dismiss();
                    render();
                }).setNegativeButton(t("Cancel"),null).show());
            item("\u25ce",t("Language"),language(),this::chooseLanguage);
            item("\u25c7", t("Calendars"), t("Personal, work, and family"), this::chooseCalendars);
            item("\u2726", t("Holiday calendars"), t("Show holidays from additional locations"), this::chooseHolidayRegions);
            item("\u25ce", t("Calendar visibility"), t("Birthdays, public holidays, festivals, and moon phases"), this::setVisibleCategories);
        } else if (section.equals("Weather and countdown")) {
            item("\u2600", t("Weather"), data.prefs.getBoolean("weatherEnabled",false) ? data.prefs.getString("weatherCity","") : t("Off"), this::editWeather);
            item("\u25f7", t("Countdown"), DayExtras.countdown(data, LocalDate.now()),
                () -> editCountdown(data.prefs.getString("countdownTitle",""), LocalDate.parse(data.prefs.getString("countdownDate", selected.toString()))));
        } else {
            item("\u25f7",t("Notifications"),t(notifications()?"On":"Off"),this::notificationPrompt);
            integration("\u25c7","google","Google Calendar","Read events already synced to this phone.",Manifest.permission.READ_CALENDAR,2);
            if (data.prefs.getBoolean("google", false)) item("\u002b", t("Add to Google Calendar"), t("Choose a calendar and invite guests"), () -> googleEvent(-1, selected));
            integration("\u2726","contacts","Contact birthdays","Show birthdays from this phone’s contacts.",Manifest.permission.READ_CONTACTS,3);
            item("\u21c4", t("Calendar files"), t("Import, export, and backups"), this::fileMenu);
        }
    }

    private void widgets() {
        item("\u25a3", t("Widget background"),
            DayExtras.photo(this).exists() ? t("Gallery photo selected") : t("Default glass background"), this::widgetPhoto);
        android.widget.RemoteViews month = MonthWidget.preview(this);
        widgetPreview("Compact month", "3 × 3", MonthWidget.Small.class, month, 172, 156);
        widgetPreview("Medium month", "4 × 3", MonthWidget.class, month, 227, 168);
        widgetPreview("Large month", "5 × 4", MonthWidget.Large.class, month, 286, 220);
        widgetPreview("Countdown", "3 × 1", CountdownWidget.class, CountdownWidget.preview(this), 186, 64);
        widgetPreview("Agenda", "4 × 2", AgendaWidget.class, AgendaWidget.preview(this), 227, 108);
    }

    private void widgetPreview(String title, String size, Class<?> provider, android.widget.RemoteViews remote, int width, int height) {
        LinearLayout card = column();
        card.setBackground(glass(false, 22));
        card.setPadding(dp(12), dp(9), dp(12), dp(11));
        LinearLayout header = row();
        weight(header, label(t(title) + "  ·  " + size, 15, INK, true), 0);
        header.addView(pill(t("Add"), true, () -> {
            android.appwidget.AppWidgetManager manager = android.appwidget.AppWidgetManager.getInstance(this);
            if (!manager.isRequestPinAppWidgetSupported() ||
                !manager.requestPinAppWidget(new ComponentName(this, provider), null, null))
                editorError("Add Pixel Calender through your launcher widgets.");
        }));
        add(card, header, 0);
        FrameLayout frame = new FrameLayout(this);
        frame.addView(remote.apply(this, frame), new FrameLayout.LayoutParams(-1, -1));
        frame.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        View cover = new View(this);
        cover.setClickable(true);
        frame.addView(cover, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
            Math.min(dp(width), getResources().getDisplayMetrics().widthPixels - dp(62)), dp(height));
        params.topMargin = dp(8);
        params.gravity = Gravity.CENTER_HORIZONTAL;
        card.addView(frame, params);
        add(body, card, 9);
    }


    private void integration(String icon,String key,String title,String detail,String permission,int request) {
        boolean enabled=data.prefs.getBoolean(key,false)&&data.allowed(permission);
        item(icon,t(title),t(enabled?"On":"Off")+"  \u00b7  "+t(detail),()->{
            if (enabled) setIntegration(key,false);
            else glassDialog().setTitle(t(title)).setMessage(t(detail)).setNegativeButton(t("Not now"),null)
                .setPositiveButton(t("Allow"),(dialog,which)->{
                    if (data.allowed(permission)) setIntegration(key,true);
                    else requestPermissions(new String[]{permission},request);
                }).show();
        });
    }

    private void setIntegration(String key,boolean enabled) {
        data.prefs.edit().putBoolean(key,enabled).apply();
        AgendaWidget.refresh(this);
        render();
    }

    private boolean notifications() { return getSystemService(NotificationManager.class).areNotificationsEnabled(); }

    private void notificationPrompt() {
        glassDialog().setTitle(t("Allow notifications?"))
            .setMessage(t("Notifications deliver reminders at the time you pick. If you skip this, your calendar and events will still work, but reminder alerts will be off."))
            .setNegativeButton(t("Not now"),null).setPositiveButton(t("Allow"),(dialog,which)->{
                if (!notifications()&&android.os.Build.VERSION.SDK_INT>=33&&
                    (!data.prefs.getBoolean("notificationsAsked",false)||shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS))) {
                    data.prefs.edit().putBoolean("notificationsAsked",true).apply();
                    requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},1);
                } else startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()));
            }).show();
    }

    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] result) {
        super.onRequestPermissionsResult(request,permissions,result);
        if (request == 35) {
            Runnable pending = afterCalendarPermission;
            afterCalendarPermission = null;
            if (pending != null && data.allowed(Manifest.permission.WRITE_CALENDAR) && data.allowed(Manifest.permission.READ_CALENDAR)) pending.run();
            return;
        }
        boolean granted=result.length>0&&result[0]==android.content.pm.PackageManager.PERMISSION_GRANTED;
        if(request==2) setIntegration("google",granted);
        else if(request==3) setIntegration("contacts",granted);
        else render();
    }

    private void newEventMenu() {
        String[] actions = {"New event", "Quick Add", "From template", "New task"};
        glassDialog().setTitle(t("Add event")).setItems(Arrays.stream(actions).map(this::t).toArray(String[]::new),
            (dialog, index) -> {
                if (index == 0) editor(null);
                if (index == 1) quickAdd();
                if (index == 2) chooseTemplate();
                if (index == 3) taskEditor(null, selected);
            }).setNegativeButton(t("Cancel"), null).show();
    }

    private void quickAdd() {
        LinearLayout panel = column();
        panel.setPadding(dp(16), dp(8), dp(16), dp(10));
        EditText input = input("Dentist tomorrow at 4 PM", "", false);
        add(panel, input, 0);
        AlertDialog dialog = glassDialog().setTitle(t("Quick Add")).setView(panel)
            .setNegativeButton(t("Cancel"), null).setPositiveButton(t("Preview"), null).create();
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            try {
                String line = input.getText().toString().trim();
                if (line.isEmpty()) { input.setError(t("Enter an event title.")); return; }
                CalendarData.Entry event = QuickEntry.parse(line, LocalDate.now(), selected);
                dialog.dismiss();
                editor(null, null, event.day, 0, event);
            } catch (IllegalArgumentException | DateTimeException | ArithmeticException invalid) {
                input.setError(t("Try a date, a time, and a supported reminder interval."));
            }
        });
    }

    private void taskPage() {
        subheading("Tasks");
        add(body, pill(t("New task"), true, () -> taskEditor(null, null)), 12);
        if (tasks.isEmpty()) item("\u25cb", t("No tasks"), "", null);
        for (Organizer.Task task : tasks) taskRow(task);
    }

    private void taskRow(Organizer.Task task) {
        LinearLayout row = row();
        row.setPadding(dp(8), dp(5), dp(8), dp(5));
        row.setBackground(glass(false, 20));
        CheckBox done = new CheckBox(this);
        done.setContentDescription(task.title + ", " + t("Mark complete"));
        done.setChecked(task.done);
        done.setButtonTintList(android.content.res.ColorStateList.valueOf(accent));
        row.addView(done, dp(43), dp(46));
        LinearLayout content = column();
        TextView name = label(task.title, 15, INK, true);
        if (task.done) name.setPaintFlags(name.getPaintFlags() | android.graphics.Paint.STRIKE_THRU_TEXT_FLAG);
        add(content, name, 0);
        String due = task.due == null ? t("No due date") : date(task.due, "EEE, MMM d");
        if (!task.done && task.due != null && task.due.isBefore(LocalDate.now())) due = t("Overdue") + "  \u00b7  " + due;
        add(content, label(due, 12, MUTED, false), 4);
        content.setOnClickListener(view -> taskEditor(task, task.due));
        weight(row, content, 0);
        done.setOnCheckedChangeListener((button, active) -> {
            if (new Organizer(data).task(new Organizer.Task(task.id, task.title, task.due, active), false)) render();
            else saveError();
        });
        add(body, row, 7);
    }

    private void taskEditor(Organizer.Task task, LocalDate initialDate) {
        LinearLayout panel = column();
        panel.setPadding(dp(16), dp(8), dp(16), dp(10));
        EditText title = input("Title", task == null ? "" : task.title, true);
        add(panel, title, 0);
        LocalDate[] due = {initialDate};
        TextView dateButton = pill("", false, () -> {});
        Runnable update = () -> dateButton.setText(due[0] == null ? t("No due date") : date(due[0], "EEE, MMM d, yyyy"));
        dateButton.setOnClickListener(view -> glassDialog().setTitle(t("Due date"))
            .setItems(new String[]{t("Choose date"), t("Today"), t("Tomorrow"), t("No due date")}, (dialog, index) -> {
                if (index == 0) chooseDate(due[0] == null ? LocalDate.now() : due[0], value -> { due[0] = value; update.run(); });
                else { due[0] = index == 3 ? null : LocalDate.now().plusDays(index - 1); update.run(); }
            }).show());
        update.run();
        add(panel, dateButton, 8);
        AlertDialog.Builder builder = glassDialog().setTitle(t(task == null ? "New task" : "Edit task")).setView(panel)
            .setNegativeButton(t("Cancel"), null).setPositiveButton(t("Save"), null);
        if (task != null) builder.setNeutralButton(t("Delete"), (dialog, which) -> {
            if (new Organizer(data).task(task, true)) render(); else saveError();
        });
        AlertDialog dialog = builder.create();
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            String name = title.getText().toString().trim();
            if (name.isEmpty()) { title.setError(t("Title")); return; }
            Organizer.Task value = new Organizer.Task(task == null ? UUID.randomUUID().toString() : task.id, name, due[0], task != null && task.done);
            if (!new Organizer(data).task(value, false)) { saveError(); return; }
            dialog.dismiss();
            render();
        });
    }

    private void saveTemplate(CalendarData.Entry entry) {
        LinearLayout panel = column();
        panel.setPadding(dp(16), dp(8), dp(16), dp(10));
        EditText name = input("Template name", entry.title, true);
        add(panel, name, 0);
        AlertDialog dialog = glassDialog().setTitle(t("Save as template")).setView(panel)
            .setNegativeButton(t("Cancel"), null).setPositiveButton(t("Save"), null).create();
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            String title = name.getText().toString().trim();
            if (title.isEmpty()) { name.setError(t("Template name")); return; }
            CalendarData.Entry template = new CalendarData.Entry(UUID.randomUUID().toString(), title, entry.note, entry.day,
                entry.time, 0, entry.alerts, entry.allDay, false, entry.duration, entry.location, entry.link, entry.calendar,
                null, Collections.emptySet(), entry.zoneId);
            if (!new Organizer(data).template(template, false)) { saveError(); return; }
            dialog.dismiss();
        });
    }

    private void chooseTemplate() {
        Organizer organizer = new Organizer(data);
        List<CalendarData.Entry> templates = organizer.templates();
        if (templates.isEmpty()) { editorError("Save an existing event as a template to reuse it here."); return; }
        glassDialog().setTitle(t("Event templates")).setItems(templates.stream().map(entry -> entry.title).toArray(String[]::new),
            (dialog, index) -> {
                CalendarData.Entry entry = templates.get(index);
                glassDialog().setTitle(entry.title).setItems(new String[]{t("Use template"), t("Delete template")}, (selection, action) -> {
                    if (action == 0) editor(null, null, selected, 0, entry.duplicate(selected));
                    else if (!organizer.template(entry, true)) saveError();
                }).show();
            }).setNegativeButton(t("Cancel"), null).show();
    }

    private String zoneCaption(String zone) {
        return t("Time zone") + "  \u00b7  " + (zone.isEmpty() ? t("Device time zone") : zone);
    }

    private void chooseZone(String[] zone, TextView button) {
        LinearLayout panel = column();
        panel.setPadding(dp(16), dp(8), dp(16), dp(10));
        EditText query = input("Search cities or zones", "", true);
        add(panel, query, 0);
        ListView list = new ListView(this);
        panel.addView(list, -1, dp(235));
        List<String> zones = new ArrayList<>(ZoneId.getAvailableZoneIds());
        Collections.sort(zones);
        String device = t("Device time zone");
        AlertDialog dialog = glassDialog().setTitle(t("Time zone")).setView(panel).setNegativeButton(t("Cancel"), null).create();
        List<String> visible = new ArrayList<>();
        Runnable filter = () -> {
            String search = query.getText().toString().trim().toLowerCase(Locale.ROOT).replace(' ', '_');
            visible.clear();
            if (search.isEmpty()) {
                visible.add(device);
                visible.addAll(new LinkedHashSet<>(Arrays.asList(ZoneId.systemDefault().getId(), "UTC", "Asia/Kolkata",
                    "America/New_York", "America/Los_Angeles", "Europe/London", "Asia/Singapore", "Asia/Tokyo")));
            }
            for (String name : zones) {
                if (visible.size() >= 60) break;
                if (name.toLowerCase(Locale.ROOT).contains(search) && !visible.contains(name)) visible.add(name);
            }
            list.setAdapter(new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, new ArrayList<>(visible)) {
                @Override public View getView(int index, View reusable, ViewGroup parent) {
                    TextView value = reusable instanceof TextView ? (TextView) reusable : label("", 15, INK, false);
                    value.setText(getItem(index));
                    value.setMinHeight(dp(43));
                    value.setPadding(dp(7), dp(4), dp(7), dp(4));
                    return value;
                }
            });
        };
        query.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) { filter.run(); }
            @Override public void afterTextChanged(android.text.Editable text) {}
        });
        list.setOnItemClickListener((parent, view, index, id) -> {
            zone[0] = visible.get(index).equals(device) ? "" : visible.get(index);
            button.setText(zoneCaption(zone[0]));
            dialog.dismiss();
        });
        filter.run();
        dialog.show();
    }

    private LocalDate occurrenceFor(CalendarData.Entry entry, LocalDate day) {
        List<LocalDate> occurrences = entry.occurrencesOn(day);
        for (LocalDate occurrence : occurrences) if (entry.displayStart(occurrence).toLocalDate().equals(day)) return occurrence;
        return occurrences.isEmpty() ? entry.day : occurrences.get(occurrences.size() - 1);
    }

    private void warnConflicts(CalendarData.Entry draft, CalendarData.Entry old, Runnable save) {
        if (draft.allDay || draft.duration == 0) { save.run(); return; }
        LocalDate occurrence = draft.repeat == 0 ? draft.day : draft.nextOccurrence(System.currentTimeMillis() - 86400000L, 0);
        if (occurrence == null) { save.run(); return; }
        LocalDateTime start = draft.displayStart(occurrence), end = draft.displayEnd(occurrence);
        LocalDate first = start.toLocalDate(), last = end.toLocalDate();
        List<CalendarData.Entry> existing = data.entries();
        if (old != null) existing.removeIf(entry -> entry.id.equals(old.id));
        Set<String> overlaps = new LinkedHashSet<>();
        for (CalendarData.Entry entry : existing) {
            if (entry.allDay) continue;
            for (LocalDate day = first; !day.isAfter(last); day = day.plusDays(1)) {
                for (LocalDate other : entry.occurrencesOn(day)) {
                    LocalDateTime begins = entry.displayStart(other), ends = entry.displayEnd(other);
                    if (begins.isBefore(end) && ends.isAfter(start)) overlaps.add(entry.title + "  \u00b7  " + t(CalendarData.CALENDARS[entry.calendar]));
                }
            }
        }
        data.linked(first, last).values().forEach(items -> {
            for (CalendarData.LinkedItem event : items) {
                if (!event.allDay && event.begin != null && event.end != null &&
                    event.begin.isBefore(end) && event.end.isAfter(start)) overlaps.add((event.title == null ? t("Event") : event.title) +
                        "  \u00b7  " + (event.source.isEmpty() ? t("Google Calendar") : event.source));
            }
        });
        if (overlaps.isEmpty()) save.run();
        else glassDialog().setTitle(t("Overlapping events")).setMessage(String.join("\n", overlaps))
            .setNegativeButton(t("Back"), null).setPositiveButton(t("Save anyway"), (dialog, which) -> save.run()).show();
    }

    private void setVisibleCategories() {
        String[] keys = {"Birthdays", "Public holidays", "Festivals", "Moon phases"};
        boolean[] selected = new boolean[keys.length];
        for (int i = 0; i < keys.length; i++) selected[i] = data.shown(keys[i]);
        glassDialog().setTitle(t("Calendar visibility")).setMultiChoiceItems(Arrays.stream(keys).map(this::t).toArray(String[]::new),
            selected, (dialog, index, checked) -> selected[index] = checked)
            .setNegativeButton(t("Cancel"), null).setPositiveButton(t("Save"), (dialog, button) -> {
                SharedPreferences.Editor edit = data.prefs.edit();
                for (int i = 0; i < keys.length; i++) edit.putBoolean("show." + keys[i], selected[i]);
                edit.apply();
                AgendaWidget.refresh(this);
                render();
            }).show();
    }

    private void refreshWeather(String city, boolean force) {
        DayExtras.weatherRefresh(data, city, force, success -> runOnUiThread(() -> {
            if (isFinishing() || isDestroyed()) return;
            if (force && !success) editorError("Could not load weather. Check the city and connection.");
            if (success && (page.startsWith("settings") || page.equals("calendar"))) render();
        }));
    }

    private void editWeather() {
        WeatherPlaces places;
        try {
            if (weatherPlaces == null) weatherPlaces = new WeatherPlaces(getApplicationContext());
            places = weatherPlaces;
        } catch (java.io.IOException missing) {
            editorError("Weather locations are unavailable.");
            return;
        }
        Locale locale = data.locale();
        List<String> codes = places.codes(locale);
        String[] countries = codes.stream().map(code -> WeatherPlaces.country(code, locale)).toArray(String[]::new);
        searchableWeatherList(t("Choose weather country"), "Search countries", countries,
            index -> chooseWeatherRegion(places, codes.get(index), countries[index]), "Turn off", () -> {
                data.prefs.edit().putBoolean("weatherEnabled", false).apply();
                render();
            });
    }

    private void chooseWeatherRegion(WeatherPlaces places, String code, String country) {
        Map<String, List<WeatherPlaces.City>> groups = new TreeMap<>(java.text.Collator.getInstance(data.locale()));
        for (WeatherPlaces.City city : places.countries.get(code)) {
            String region = places.region(code, city.subdivision);
            groups.computeIfAbsent(region, key -> new ArrayList<>()).add(city);
        }
        String[] names = groups.keySet().toArray(new String[0]);
        searchableWeatherList(t("Choose state or region") + "  ·  " + country, "Search states or regions", names, index -> {
            String region = names[index];
            chooseWeatherCity(groups.get(region), region, country, () -> chooseWeatherRegion(places, code, country));
        }, "Back", this::editWeather);
    }

    private void searchableWeatherList(String title, String hint, String[] names,
                                       java.util.function.IntConsumer select, String action, Runnable goBack) {
        LinearLayout panel = column();
        panel.setPadding(dp(16), dp(6), dp(16), 0);
        panel.setFocusableInTouchMode(true);
        EditText query = input(hint, "", true);
        add(panel, query, 0);
        ListView list = new ListView(this);
        panel.addView(list, -1, dp(275));
        TextView empty = label(t("No results"), 14, MUTED, false);
        empty.setVisibility(View.GONE);
        add(panel, empty, 4);

        List<Integer> matches = new ArrayList<>();
        String[] normalized = Arrays.stream(names).map(MainActivity::weatherSearchKey).toArray(String[]::new);
        AlertDialog dialog = glassDialog().setTitle(title).setView(panel)
            .setNeutralButton(t(action), (view, index) -> goBack.run()).setNegativeButton(t("Cancel"), null).create();
        Runnable filter = () -> {
            String key = weatherSearchKey(query.getText().toString().trim());
            matches.clear();
            List<String> visible = new ArrayList<>();
            for (int index = 0; index < names.length; index++) if (normalized[index].contains(key)) {
                matches.add(index);
                visible.add(names[index]);
            }
            list.setVisibility(visible.isEmpty() ? View.GONE : View.VISIBLE);
            empty.setVisibility(visible.isEmpty() ? View.VISIBLE : View.GONE);
            list.setAdapter(new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, visible) {
                @Override public View getView(int index, View reusable, ViewGroup parent) {
                    TextView row = reusable instanceof TextView ? (TextView) reusable : label("", 15, INK, false);
                    row.setText(getItem(index));
                    row.setMinHeight(dp(45));
                    row.setPadding(dp(8), dp(4), dp(8), dp(4));
                    return row;
                }
            });
        };
        query.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) { filter.run(); }
            @Override public void afterTextChanged(android.text.Editable text) {}
        });
        list.setOnItemClickListener((parent, view, index, id) -> {
            int originalIndex = matches.get(index);
            dialog.dismiss();
            select.accept(originalIndex);
        });
        filter.run();
        panel.requestFocus();
        if (dialog.getWindow() != null) dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        dialog.show();
    }

    private static String weatherSearchKey(String value) {
        return java.text.Normalizer.normalize(value, java.text.Normalizer.Form.NFD)
            .replaceAll("\\p{M}+", "").toLowerCase(Locale.ROOT);
    }

    private void chooseWeatherCity(List<WeatherPlaces.City> list, String region, String country, Runnable back) {
        List<WeatherPlaces.City> cities = new ArrayList<>(list);
        cities.sort(Comparator.comparingLong((WeatherPlaces.City city) -> city.population).reversed());
        Map<String, Integer> counts = new HashMap<>();
        for (WeatherPlaces.City city : cities) counts.put(city.name, counts.getOrDefault(city.name, 0) + 1);
        String[] labels = cities.stream().map(city -> counts.get(city.name) == 1 ? city.name :
            city.name + "  ·  " + city.latitude + ", " + city.longitude).toArray(String[]::new);
        glassDialog().setTitle(region).setItems(labels, (dialog, index) -> {
            WeatherPlaces.City city = cities.get(index);
            String name = city.name + ", " + region + ", " + country;
            Toast.makeText(this, t("Loading forecast"), Toast.LENGTH_SHORT).show();
            DayExtras.weatherRefresh(data, name, city.latitude, city.longitude, true, success -> runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (!success) editorError("Could not load weather. Check your connection.");
                else render();
            }));
        }).setNeutralButton(t("Back"), (dialog, index) -> back.run())
            .setNegativeButton(t("Cancel"), null).show();
    }


    private void editCountdown(String title, LocalDate initialDate) {
        LinearLayout fields = column();
        fields.setPadding(dp(16), dp(6), dp(16), dp(8));
        EditText name = input("Countdown name", title, true);
        LocalDate[] date = {initialDate};
        TextView day = pill(initialDate.toString(), false, () -> {});
        day.setOnClickListener(view -> chooseDate(date[0], chosen -> { date[0] = chosen; day.setText(chosen.toString()); }));
        add(fields, name, 0);
        add(fields, day, 6);
        AlertDialog dialog = glassDialog().setTitle(t("Pin countdown")).setView(fields).setNeutralButton(t("Remove"), (view, index) -> {
            data.prefs.edit().remove("countdownDate").remove("countdownTitle").apply();
            AgendaWidget.refresh(this);
            render();
        }).setNegativeButton(t("Cancel"), null).setPositiveButton(t("Save"), null).create();
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            String text = name.getText().toString().trim();
            if (text.isEmpty()) { name.setError(t("Countdown name")); return; }
            data.prefs.edit().putString("countdownTitle", text).putString("countdownDate", date[0].toString()).apply();
            dialog.dismiss();
            AgendaWidget.refresh(this);
            render();
        });
    }

    private void widgetPhoto() {
        glassDialog().setTitle(t("Widget background")).setItems(new String[]{t("Choose photo"), t("Use default background")}, (dialog, index) -> {
            if (index == 0) startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("image/*"), 66);
            else {
                if (DayExtras.photo(this).exists() && !DayExtras.photo(this).delete()) { saveError(); return; }
                AgendaWidget.refresh(this);
                render();
            }
        }).show();
    }


    private void chooseDate(LocalDate date, java.util.function.Consumer<LocalDate> change) {
        new DatePickerDialog(this, R.style.GlassDialog, (picker, year, month, day) -> change.accept(LocalDate.of(year, month + 1, day)),
            date.getYear(), date.getMonthValue() - 1, date.getDayOfMonth()).show();
    }

    private void editorError(String message) {
        Toast.makeText(this, t(message), Toast.LENGTH_LONG).show();
    }

    private void eventActions(CalendarData.Entry entry, LocalDate day) {
        LocalDate occurrenceDate = occurrenceFor(entry, day);
        boolean occurrence = entry.displayStart(occurrenceDate).toLocalDate().equals(day);
        List<String> labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        if (entry.repeat > 0 && occurrence) {
            labels.add(t("This occurrence"));
            actions.add(() -> editor(entry, null, occurrenceDate, 1));
            if (occurrenceDate.isAfter(entry.day)) {
                labels.add(t("This and following"));
                actions.add(() -> editor(entry, null, occurrenceDate, 2));
            }
        }
        labels.add(t(entry.repeat > 0 ? "Entire series" : "Edit event"));
        actions.add(() -> editor(entry));
        labels.add(t("Pin countdown"));
        actions.add(() -> editCountdown(entry.title, day));
        labels.add(t("Duplicate"));
        actions.add(() -> editor(null, null, occurrenceDate, 0, entry.duplicate(occurrenceDate)));
        labels.add(t("Save as template"));
        actions.add(() -> saveTemplate(entry));
        if (data.prefs.getBoolean("google", false)) {
            labels.add(t("Copy to Google Calendar"));
            actions.add(() -> syncEditor(-1, occurrenceDate, entry));
        }
        if (entry.link.startsWith("https://") || entry.link.startsWith("http://")) {
            labels.add(t("Open meeting link"));
            actions.add(() -> {
                try { startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(entry.link))); }
                catch (ActivityNotFoundException missing) { editorError("No app can open this link."); }
            });
        }
        if (actions.size() == 1) actions.get(0).run();
        else glassDialog().setTitle(entry.title).setItems(labels.toArray(new String[0]),
            (dialog, which) -> actions.get(which).run()).setNegativeButton(t("Cancel"), null).show();
    }

    private CalendarData.Entry restrict(CalendarData.Entry entry, LocalDate day, int scope) {
        if (scope == 2) return entry.range(day.minusDays(1), entry.skipped);
        Set<LocalDate> exceptions = new HashSet<>(entry.skipped);
        exceptions.add(day);
        return entry.range(entry.until, exceptions);
    }

    private void confirmDelete(CalendarData.Entry entry, LocalDate day, int scope) {
        String message = scope == 1 ? "Remove this occurrence?" : scope == 2
            ? "Remove this and following occurrences?" : "This removes every occurrence and its notification.";
        glassDialog().setTitle(t("Delete event?")).setMessage(t(message)).setNegativeButton(t("Cancel"), null)
            .setPositiveButton(t("Delete"), (dialog, which) -> {
                boolean saved = scope == 0 ? data.change(entry, true) : data.change(restrict(entry, day, scope), false);
                if (saved) render(); else saveError();
            }).show();
    }

    private void editor(CalendarData.Entry old) {
        editor(old, null, selected, 0);
    }

    private void editor(CalendarData.Entry old, String contactName, LocalDate initialDay) {
        editor(old, contactName, initialDay, 0);
    }

    private void editor(CalendarData.Entry old, String contactName, LocalDate initialDay, int scope) {
        editor(old, contactName, initialDay, scope, null);
    }

    private void editor(CalendarData.Entry old, String contactName, LocalDate initialDay, int scope, CalendarData.Entry preset) {
        CalendarData.Entry defaults = old == null ? preset : old;
        String[] zone = {defaults == null ? "" : defaults.zoneId};
        boolean fromContact = contactName != null;
        LocalDate[] day={preset != null ? preset.day : old==null || scope != 0 ? initialDay : old.day};
        LocalTime now = LocalTime.now();
        LocalTime suggested = now.plusHours(1).truncatedTo(java.time.temporal.ChronoUnit.HOURS);
        if (initialDay.equals(LocalDate.now()) && suggested.isBefore(now)) suggested = LocalTime.of(23, 59);
        LocalTime[] time = {defaults != null ? defaults.time : fromContact ? LocalTime.of(9, 0) : suggested};
        int[] repeat={old==null || scope == 1 ? 0 : old.repeat};
        int[] calendar = {defaults == null ? 0 : defaults.calendar};
        LocalDate[] until = {old == null || scope == 1 ? null : old.until};
        LocalDate[] endDay = {null};
        LocalTime[] endTime = {null};
        int[] alerts = {defaults == null || defaults.alerts == 0 ? CalendarData.AT_TIME : defaults.alerts};
        LinearLayout fields=column();
        fields.setPadding(dp(16),dp(6),dp(16),dp(15));
        EditText title=input("Title",defaults==null?(fromContact?contactName:""):defaults.title,true);
        EditText notes=input("Notes",defaults==null?"":defaults.note,false);
        add(fields,title,0);
        add(fields,notes,5);
        EditText location = input("Event location", defaults == null ? "" : defaults.location, true);
        EditText link = input("Meeting link", defaults == null ? "" : defaults.link, true);
        TextView group = pill(t(CalendarData.CALENDARS[calendar[0]]), false, () -> {});
        group.setOnClickListener(view -> glassDialog().setTitle(t("Calendars"))
            .setSingleChoiceItems(Arrays.stream(CalendarData.CALENDARS).map(this::t).toArray(String[]::new), calendar[0], (dialog, index) -> {
                calendar[0] = index;
                group.setText(t(CalendarData.CALENDARS[index]));
                dialog.dismiss();
            }).setNegativeButton(t("Cancel"), null).show());
        Switch birthday = toggle("Birthday", fromContact || (old != null && old.birthday));
        add(fields, birthday, 5);
        Switch allDay=toggle("All day",defaults!=null&&defaults.allDay);
        Switch reminder=toggle("Send a notification",defaults!=null&&defaults.reminder);
        add(fields,allDay,4);

        LinearLayout when=row();
        TextView dateButton=pill(date(day[0],"EEE, MMM d, yyyy"),false,()->{});
        dateButton.setOnClickListener(v->new DatePickerDialog(this,R.style.GlassDialog,(picker,year,month,dayOfMonth)->{
            day[0]=LocalDate.of(year,month+1,dayOfMonth);
            dateButton.setText(date(day[0],"EEE, MMM d, yyyy"));
        },day[0].getYear(),day[0].getMonthValue()-1,day[0].getDayOfMonth()).show());
        TextView timeButton=pill(data.time(time[0]),false,()->{});
        timeButton.setOnClickListener(v -> pickTime(time[0], value -> { time[0] = value; timeButton.setText(data.time(value)); }));
        weight(when,dateButton,0);
        LinearLayout.LayoutParams timeParams=new LinearLayout.LayoutParams(-2,-2);
        timeParams.setMarginStart(dp(8));
        when.addView(timeButton,timeParams);
        add(fields,when,6);
        long initialDuration = defaults == null ? 60 : defaults.duration;
        TextView end = pill("", false, () -> {});
        Runnable updateEnd = () -> end.setText(t("End") + "  \u00b7  " +
            (endDay[0] == null ? t("Automatic") : date(endDay[0], "MMM d") +
                (allDay.isChecked() ? "" : "  " + data.time(endTime[0]))));
        end.setOnClickListener(view -> {
            LocalDateTime automatic = day[0].atTime(time[0]).plusMinutes(initialDuration);
            LocalDate initialEnd = endDay[0] != null ? endDay[0] : allDay.isChecked()
                ? day[0].plusDays(Math.max(1, initialDuration / 1440) - 1) : automatic.toLocalDate();
            chooseDate(initialEnd, chosen -> {
                if (allDay.isChecked()) {
                    endDay[0] = chosen;
                    endTime[0] = LocalTime.MIDNIGHT;
                    updateEnd.run();
                } else pickTime(endTime[0] == null ? automatic.toLocalTime() : endTime[0], value -> {
                    endDay[0] = chosen;
                    endTime[0] = value;
                    updateEnd.run();
                });
            });
        });
        updateEnd.run();
        add(fields, end, 5);
        TextView zoneButton = pill(zoneCaption(zone[0]), false, () -> {});
        zoneButton.setOnClickListener(view -> chooseZone(zone, zoneButton));
        add(fields, zoneButton, 5);
        add(fields,reminder,6);
        TextView alertButton = pill(alertSummary(alerts[0]), false, () -> {});
        alertButton.setOnClickListener(view -> chooseAlerts(alerts, alertButton));
        add(fields, alertButton, 5);
        TextView repeatButton=pill(t("Repeat")+"  \u00b7  "+t(CalendarData.REPEAT[repeat[0]]),false,()->{});
        repeatButton.setOnClickListener(v->glassDialog().setTitle(t("Repeat"))
            .setSingleChoiceItems(Arrays.stream(CalendarData.REPEAT).map(this::t).toArray(String[]::new),repeat[0],(dialog,which)->{
                repeat[0]=which;
                repeatButton.setText(t("Repeat")+"  \u00b7  "+t(CalendarData.REPEAT[which]));
                dialog.dismiss();
            }).setNegativeButton(t("Cancel"),null).show());
        add(fields,repeatButton,5);
        TextView repeatEnd = pill("", false, () -> {});
        Runnable updateRepeatEnd = () -> repeatEnd.setText(t("Repeat ends") + "  \u00b7  " +
            (until[0] == null ? t("Never") : date(until[0], "MMM d, yyyy")));
        repeatEnd.setOnClickListener(view -> glassDialog().setTitle(t("Repeat ends"))
            .setItems(new String[]{t("Never"), t("Choose date")}, (dialog, choice) -> {
                if (choice == 0) { until[0] = null; updateRepeatEnd.run(); }
                else chooseDate(until[0] == null ? day[0].plusMonths(1) : until[0], value -> {
                    until[0] = value;
                    updateRepeatEnd.run();
                });
            }).show());
        updateRepeatEnd.run();
        add(fields, repeatEnd, 5);
        add(fields, group, 5);
        add(fields, location, 5);
        add(fields, link, 5);
        Runnable updateFields = () -> {
            boolean birthdayMode = birthday.isChecked();
            boolean hasReminder = reminder.isChecked();
            allDay.setVisibility(birthdayMode ? View.GONE : View.VISIBLE);
            repeatButton.setVisibility(birthdayMode || scope == 1 ? View.GONE : View.VISIBLE);
            end.setVisibility(birthdayMode ? View.GONE : View.VISIBLE);
            zoneButton.setVisibility(birthdayMode || allDay.isChecked() ? View.GONE : View.VISIBLE);
            repeatEnd.setVisibility(birthdayMode || scope == 1 ? View.GONE : View.VISIBLE);
            alertButton.setVisibility(hasReminder ? View.VISIBLE : View.GONE);
            timeButton.setVisibility((birthdayMode || allDay.isChecked()) && !hasReminder ? View.GONE : View.VISIBLE);
        };
        birthday.setOnCheckedChangeListener((button, checked) -> updateFields.run());
        allDay.setOnCheckedChangeListener((button, checked) -> updateFields.run());
        reminder.setOnCheckedChangeListener((button, checked) -> updateFields.run());
        updateFields.run();

        ScrollView scroll=new ScrollView(this);
        scroll.addView(fields);
        AlertDialog.Builder builder=glassDialog()
            .setTitle(t(fromContact ? "Birthday" : old==null?"New event":"Edit event")).setView(scroll).setPositiveButton(t("Save"),null)
            .setNegativeButton(t("Cancel"),null);
        if (old != null) builder.setNeutralButton(t("Delete"), (dialog, which) -> confirmDelete(old, initialDay, scope));
        AlertDialog dialog=builder.create();
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String name=title.getText().toString().trim();
            if (name.isEmpty()) { title.setError(t("Title"));return; }
            boolean isBirthday = birthday.isChecked();
            boolean isAllDay = isBirthday || allDay.isChecked();
            int frequency = isBirthday && scope != 1 ? 4 : repeat[0];
            LocalDate limit = frequency == 0 ? null : until[0];
            if (limit != null && limit.isBefore(day[0])) { editorError("The repeat end must follow the start."); return; }
            long duration = isBirthday ? 1440 : initialDuration;
            if (!isBirthday && endDay[0] != null) {
                LocalDateTime startAt = day[0].atTime(isAllDay ? LocalTime.MIDNIGHT : time[0]);
                LocalDateTime endAt = isAllDay ? endDay[0].plusDays(1).atStartOfDay() : endDay[0].atTime(endTime[0]);
                duration = java.time.temporal.ChronoUnit.MINUTES.between(startAt, endAt);
                if (duration <= 0 || duration > 527040) { editorError("Choose an end after the start, within one year."); return; }
            }
            if (isAllDay) duration = Math.max(1440, duration / 1440 * 1440);
            String id = old == null || scope != 0 ? UUID.randomUUID().toString() : old.id;
            Set<LocalDate> exceptions = old != null && scope != 1 ? old.skipped : Collections.emptySet();
            CalendarData.Entry entry = new CalendarData.Entry(id, name, notes.getText().toString().trim(), day[0], time[0], frequency,
                reminder.isChecked() ? alerts[0] : 0, isAllDay, isBirthday, duration, location.getText().toString().trim(),
                link.getText().toString().trim(), calendar[0], limit, exceptions, zone[0]);
            if (entry.reminder&&entry.next(System.currentTimeMillis())<0&&
                (old==null||!old.reminder||!old.day.equals(entry.day)||!old.time.equals(entry.time)||old.alerts!=entry.alerts||old.repeat!=entry.repeat||!old.zoneId.equals(entry.zoneId))) {
                glassDialog().setTitle(t("Past reminder")).setMessage(t("Choose a future reminder time."))
                    .setPositiveButton(android.R.string.ok,null).show();
                return;
            }
            Runnable save = () -> {
                boolean saved = old == null || scope == 0 ? data.change(entry, false)
                    : data.change(Arrays.asList(restrict(old, initialDay, scope), entry), Collections.emptySet());
                if (!saved) { saveError(); return; }
                selected = entry.displayStart(entry.day).toLocalDate();
                dialog.dismiss();
                render();
                if (entry.reminder && !notifications()) notificationPrompt();
            };
            warnConflicts(entry, old, save);
        });
    }

    private static final String[] ALERT_LABELS = {"At the selected time", "10 minutes before", "30 minutes before",
        "1 hour before", "1 day before", "1 week before"};

    private String alertSummary(int mask) {
        List<String> labels = new ArrayList<>();
        for (int i = 0; i < ALERT_LABELS.length; i++) if ((mask & (1 << i)) != 0) labels.add(t(ALERT_LABELS[i]));
        return String.join(" · ", labels);
    }

    private void chooseAlerts(int[] selectedAlerts, TextView button) {
        boolean[] checked = new boolean[ALERT_LABELS.length];
        String[] labels = new String[ALERT_LABELS.length];
        for (int i = 0; i < labels.length; i++) {
            checked[i] = (selectedAlerts[0] & (1 << i)) != 0;
            labels[i] = t(ALERT_LABELS[i]);
        }
        AlertDialog dialog = glassDialog().setTitle(t("Reminder alerts")).setMultiChoiceItems(labels, checked,
                (view, index, value) -> checked[index] = value)
            .setNegativeButton(t("Cancel"), null).setPositiveButton(t("Save"), null).create();
        dialog.show();
        Button save = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        save.setEnabled(selectedAlerts[0] != 0);
        dialog.getListView().setOnItemClickListener((list, view, index, id) -> {
            checked[index] = dialog.getListView().isItemChecked(index);
            boolean any = false;
            for (boolean value : checked) any |= value;
            save.setEnabled(any);
        });
        save.setOnClickListener(view -> {
            int mask = 0;
            for (int i = 0; i < checked.length; i++) if (checked[i]) mask |= 1 << i;
            if (mask == 0) return;
            selectedAlerts[0] = mask;
            button.setText(alertSummary(mask));
            dialog.dismiss();
        });
    }

    private void pickTime(LocalTime initial, java.util.function.Consumer<LocalTime> onSave) {
        LinearLayout panel = column();
        panel.setPadding(dp(18), dp(15), dp(18), dp(12));
        panel.setFocusableInTouchMode(true);

        LinearLayout clock = row();
        EditText hour = timeField(initial.getHour() % 12 == 0 ? 12 : initial.getHour() % 12, "Hour");
        EditText minute = timeField(initial.getMinute(), "Minute");
        weight(clock, timeTile(hour, "Hour"), 0);
        TextView separator = label(":", 34, accent, true);
        separator.setGravity(Gravity.CENTER);
        clock.addView(separator, dp(24), dp(60));
        weight(clock, timeTile(minute, "Minute"), 0);
        add(panel, clock, 0);

        boolean[] afternoon = {initial.getHour() >= 12};
        LinearLayout periods = row();
        String[] markers = new java.text.DateFormatSymbols(data.locale()).getAmPmStrings();
        TextView am = pill(markers[0], !afternoon[0], () -> {});
        TextView pm = pill(markers[1], afternoon[0], () -> {});
        View.OnClickListener choosePeriod = view -> {
            afternoon[0] = view == pm;
            updatePillSelection(am, !afternoon[0]);
            updatePillSelection(pm, afternoon[0]);
        };
        am.setOnClickListener(choosePeriod);
        pm.setOnClickListener(choosePeriod);
        updatePillSelection(am, !afternoon[0]);
        updatePillSelection(pm, afternoon[0]);
        weight(periods, am, 0);
        weight(periods, pm, 8);
        add(panel, periods, 14);

        AlertDialog dialog = glassDialog().setTitle(t("Set time")).setView(panel)
            .setNegativeButton(t("Cancel"), null).setPositiveButton(t("Save"), null).create();
        panel.requestFocus();
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            int hours = readNumber(hour);
            int minutes = readNumber(minute);
            if (hours < 1 || hours > 12) {
                hour.setError("1–12");
                hour.requestFocus();
                return;
            }
            if (minutes < 0 || minutes > 59) {
                minute.setError("00–59");
                minute.requestFocus();
                return;
            }
            onSave.accept(LocalTime.of(hours % 12 + (afternoon[0] ? 12 : 0), minutes));
            dialog.dismiss();
        });
    }

    private LinearLayout timeTile(EditText field, String name) {
        LinearLayout tile = column();
        tile.setBackground(glass(false, 22));
        tile.setPadding(dp(5), dp(5), dp(5), dp(10));
        tile.addView(field, -1, dp(62));
        TextView caption = label(t(name), 13, MUTED, true);
        caption.setGravity(Gravity.CENTER);
        add(tile, caption, 0);
        return tile;
    }

    private EditText timeField(int value, String name) {
        EditText field = new EditText(this);
        field.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        field.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(2)});
        field.setText(String.format(data.locale(), "%02d", value));
        field.setTextColor(INK);
        field.setTextSize(35);
        field.setGravity(Gravity.CENTER);
        field.setPadding(0, 0, 0, 0);
        field.setBackgroundColor(Color.TRANSPARENT);
        field.setSelectAllOnFocus(true);
        field.setContentDescription(t(name));
        return field;
    }

    private int readNumber(EditText field) {
        String value = field.getText().toString();
        return value.isEmpty() ? -1 : Integer.parseInt(value);
    }

    private void updatePillSelection(TextView button, boolean active) {
        button.setSelected(active);
        button.setBackground(glass(active, 24));
        button.setTextColor(active ? 0xff1e2240 : INK);
    }

    private AlertDialog.Builder glassDialog() {
        return new AlertDialog.Builder(this,R.style.GlassDialog);
    }

    private void saveError() {
        Toast.makeText(this,t("Could not save your changes."),Toast.LENGTH_SHORT).show();
    }

    private EditText input(String key,String value,boolean single) {
        EditText edit=new EditText(this);
        edit.setTextColor(INK);
        edit.setHintTextColor(MUTED);
        edit.setHint(t(key));
        edit.setSingleLine(single);
        edit.setText(value);
        edit.setTextSize(16);
        return edit;
    }

    private Switch toggle(String key,boolean checked) {
        Switch view=new Switch(this);
        view.setText(t(key));
        view.setTextColor(INK);
        view.setMinHeight(dp(45));
        view.setChecked(checked);
        return view;
    }
}