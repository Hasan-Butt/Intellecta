import React, { useState, useEffect } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { Timer, BrainCircuit, Play, FileText, AlertCircle, ArrowLeft } from 'lucide-react';

import Sidebar from '../../components/dashboard/StudentSidebar';
import Navbar from '../../components/dashboard/Navbar';
import Avatar from '../../components/common/Avatar';
import api from '../../services/api';

// --- START: HEATMAP COMPONENTS ---

const HeatmapSquare = ({ intensity }) => {
  const bgColors = [
    'bg-[#F1F3F9]', 
    'bg-[#E2E4F0]', 
    'bg-brand-200', 
    'bg-brand-320', 
    'bg-brand-520', 
  ];

  return (
    <div 
      className={`w-full aspect-square rounded-sm transition-all duration-200 hover:ring-2 hover:ring-offset-1 hover:ring-purple-200 cursor-pointer ${bgColors[intensity]} border border-gray-100/60 print:border-gray-200 print:[print-color-adjust:exact] print:[-webkit-print-color-adjust:exact]`}
    />
  );
};

const HeatmapSection = ({ name, label, data, isUser }) => {
  const days = ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun'];
  return (
    <div className="flex-1 min-w-0 sm:min-w-[350px] w-full overflow-x-auto custom-scrollbar pb-2">
      <div className="flex justify-between items-end mb-6">
        <h3 className={`text-xs font-bold tracking-[0.2em] uppercase ${isUser ? 'text-brand-320' : 'text-brand-540'}`}>
          {name} {isUser && <span className="opacity-70">(YOU)</span>}
        </h3>
        <span className="text-xs text-gray-400 font-medium">{label}</span>
      </div>
      
      <div className="min-w-[300px]">
        <div className="grid grid-cols-7 gap-3 mb-2">
          {days.map((day, i) => (
            <div key={i} className="text-center text-[10px] font-bold text-gray-400 uppercase tracking-wider">
              {day}
            </div>
          ))}
        </div>

        <div className="grid grid-cols-7 gap-3">
          {data.map((val, idx) => (
            <div key={idx} title={`${idx < 7 ? 'Last Week' : 'This Week'}, ${days[idx % 7]}`}>
              <HeatmapSquare intensity={val} />
            </div>
          ))}
        </div>
      </div>
    </div>
  );
};

const WeeklyFocusHeatmap = ({ data }) => {
  const [filter, setFilter] = useState('high-focus');

  if (!data) return null;
  
  // Apply a visual filter mask based on state. If 'idle', invert the heatmap visuals (4 - val)
  const transformData = (sourceData) => {
    const defaultData = [1, 2, 2, 3, 1, 0, 4, 2, 3, 1, 1, 2, 4, 0];
    const target = sourceData || defaultData;
    return filter === 'idle' ? target.map(val => 4 - val) : target;
  };

  const peerData = transformData(data.peer.heatmap);
  const meData = transformData(data.me.heatmap);

  return (

    <section className="bg-[var(--bg-surface)] neu p-6 md:p-14 rounded-3xl md:rounded-[40px] border border-[var(--border-subtle)] shadow-sm mt-10 print:mt-6 print:p-8 print:shadow-none print:border-gray-200 break-inside-avoid print:break-inside-avoid">
      <header className="flex flex-col md:flex-row md:items-center justify-between mb-8 md:mb-12 gap-6 print:mb-6">
        <div>
          <h2 className="text-xl md:text-2xl font-bold text-[var(--text-primary)] tracking-tight">Weekly Focus Heatmaps</h2>
          <p className="text-gray-500 text-sm md:text-base mt-2 print:text-sm">Comparing temporal density of high-focus study hours</p>
        </div>

        <div className="flex items-center gap-2 md:gap-3 bg-[var(--bg-elevated)] p-1.5 rounded-full border border-[var(--border-subtle)] overflow-x-auto w-full md:w-auto self-start print:hidden">
          <button 
            onClick={() => setFilter('high-focus')}
            className={`flex shrink-0 items-center gap-2 px-4 md:px-6 py-2 md:py-2.5 rounded-full text-[10px] md:text-xs font-bold uppercase tracking-wider transition-all ${
              filter === 'high-focus' ? 'bg-[var(--bg-surface)] shadow-md text-[var(--primary-accent-text)]' : 'text-[var(--text-muted)] hover:text-[var(--text-primary)]'
            }`}
          >
            <span className="w-2.5 h-2.5 rounded-full bg-brand-520" />
            High Focus
          </button>
          <button 
            onClick={() => setFilter('idle')}
            className={`flex shrink-0 items-center gap-2 px-4 md:px-6 py-2 md:py-2.5 rounded-full text-[10px] md:text-xs font-bold uppercase tracking-wider transition-all ${
              filter === 'idle' ? 'bg-[var(--bg-surface)] shadow-md text-[var(--text-muted)]' : 'text-[var(--text-muted)] hover:text-[var(--text-primary)]'
            }`}
          >
            <span className="w-2.5 h-2.5 rounded-full bg-[#E2E4F0]" />
            Idle
          </button>
        </div>
      </header>

      <div className="flex flex-col xl:flex-row gap-8 xl:gap-16 print:flex-row print:gap-8">
        <HeatmapSection 
          name={data.peer.username} 
          label="Consistent" 
          data={peerData} 
          isUser={false} 
        />
        <HeatmapSection 
          name="You" 
          label="Active" 
          data={meData} 
          isUser={true} 
        />
      </div>

      <div className="mt-8 md:mt-12 flex items-center justify-end gap-2 text-[10px] font-bold text-gray-400 uppercase tracking-widest">
        <span>Less</span>
        <div className="flex gap-1.5 mx-1">
          {[0, 1, 2, 3, 4].map(val => (
            <div key={val} className="w-3 h-3 rounded-[2px] overflow-hidden">
               <HeatmapSquare intensity={val} />
            </div>
          ))}
        </div>
        <span>More</span>
      </div>
    </section>
  );
};

// --- Peer Comparison Page Title Section ---
const PeerComparisonTitle = ({ data }) => {
  if (!data || !data.me || !data.peer) return null;

  const participants = [
    { id: 1, name: data.me.username || 'You', avatarUrl: data.me.avatarUrl },
    { id: 2, name: data.peer.username || 'Peer', avatarUrl: data.peer.avatarUrl }
  ];

  return (
    <section className="w-full mb-12 print:mb-6 break-inside-avoid print:break-inside-avoid">
      {/* Branded Print Header (only visible on printed PDF) */}
      <div className="hidden print:flex items-center justify-between border-b border-gray-200 pb-3 mb-6">
        <div className="flex items-center gap-2">
          <span className="text-base font-black text-[#111827] tracking-tight">Intellecta</span>
          <span className="text-xs text-gray-500 font-semibold tracking-wide">| Peer Performance Analytics Report</span>
        </div>
        <span className="text-xs text-gray-400 font-medium">Generated on {new Date().toLocaleDateString()}</span>
      </div>

      <div className="flex flex-col md:flex-row print:flex-row md:items-center print:items-center justify-between gap-8 print:gap-4">
        <div className="space-y-2">
          <h1 className="text-4xl md:text-5xl print:text-3xl font-bold tracking-tight text-brand-540">
            Deep Peer Comparison
          </h1>
          <p className="text-gray-500 text-lg md:text-xl print:text-sm font-normal">
            Detailed performance breakdown between you and {data.peer.username}.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-3 md:gap-5 print:gap-3 bg-[var(--bg-surface)] rounded-2xl p-4 md:p-5 print:p-3 border border-[var(--border-subtle)] neu shadow-sm self-start md:self-center print:self-auto print:shadow-none">
          {/* Avatars */}
          <div className="flex -space-x-4 shrink-0">
            {participants.map((user) => (
              <div key={user.id} className="relative inline-block">
                <Avatar src={user.avatarUrl} name={user.name} size="w-10 h-10 md:w-12 md:h-12" className="ring-4 ring-[var(--bg-surface)]" />
              </div>
            ))}
          </div>

          <div className="hidden sm:block h-10 w-[1px] bg-gray-200 shrink-0" aria-hidden="true" />

          {/* Stats */}
          <div className="flex gap-2 md:gap-3">
            <div className="bg-[var(--bg-elevated)] rounded-xl px-3 py-2 md:px-4 md:py-2.5 text-center border border-[var(--border-subtle)] shadow-sm min-w-[70px] md:min-w-[80px] print:shadow-none print:[print-color-adjust:exact]">
              <span className="text-[9px] md:text-[10px] font-bold text-gray-400 uppercase tracking-[0.1em] md:tracking-[0.15em] block mb-1">Rank Delta</span>
              <div className="flex items-baseline justify-center gap-1">
                <span className="text-lg md:text-xl font-black text-brand-540 leading-none">
                  {Math.abs((data.me.globalRank || 0) - (data.peer.globalRank || 0))}
                </span>
                <span className="text-[9px] md:text-[10px] font-bold text-gray-400">pos</span>
              </div>
            </div>
            <div className="bg-[var(--bg-elevated)] rounded-xl px-3 py-2 md:px-4 md:py-2.5 text-center border border-[var(--border-subtle)] shadow-sm min-w-[70px] md:min-w-[80px] print:shadow-none print:[print-color-adjust:exact]">
              <span className="text-[9px] md:text-[10px] font-bold text-gray-400 uppercase tracking-[0.1em] md:tracking-[0.15em] block mb-1">Level Gap</span>
              <div className="flex items-baseline justify-center gap-1">
                <span className="text-lg md:text-xl font-black text-brand-205 leading-none">
                  {Math.abs((data.me.level || 0) - (data.peer.level || 0))}
                </span>
                <span className="text-[9px] md:text-[10px] font-bold text-gray-400">lvls</span>
              </div>
            </div>
          </div>
        </div>
      </div>
    </section>
  );
};

// --- Dashboard Card Wrapper ---
const Card = ({ title, subtitle, badge, children }) => (
  <section className="bg-[var(--bg-surface)] neu p-6 md:p-12 rounded-3xl md:rounded-[40px] border border-[var(--border-subtle)] shadow-sm flex flex-col h-full min-h-[400px] md:min-h-[500px] print:min-h-0 print:h-auto print:p-6 print:rounded-2xl print:border-gray-200 print:shadow-none break-inside-avoid print:break-inside-avoid">
    <div className="flex justify-between items-start mb-10 print:mb-6">
      <div>
        <h3 className="text-xl md:text-2xl print:text-lg font-bold text-[var(--text-primary)] tracking-tight">{title}</h3>
        <p className="text-sm md:text-base print:text-xs text-[var(--text-secondary)] mt-2 print:mt-1">{subtitle}</p>
      </div>
      {badge && (
        <span className="px-4 py-1.5 text-[10px] md:text-xs font-bold text-[var(--primary-accent-text)] uppercase tracking-widest bg-[var(--primary-badge-bg)] rounded-full hidden sm:block print:block print:[print-color-adjust:exact]">
          {badge}
        </span>
      )}
    </div>
    <div className="flex-1 flex flex-col justify-center">
      {children}
    </div>
  </section>
);

// --- Subject Proficiency (Radar) ---
const SubjectProficiency = ({ data, dbCategories }) => {
  if (!data || !dbCategories || dbCategories.length === 0) return null;

  // Number of axes is exactly the number of actual database categories
  const nAxes = dbCategories.length;
  
  // Angle step in radians
  const angleStep = (2 * Math.PI) / nAxes;

  // Generate radar points based on XP (normalized)
  const getPoints = (stats) => {
    // Determine max XP across all categories to scale properly. Cap minimum denominator at 100 to avoid dividing by zero.
    const maxXP = Math.max(...dbCategories.map(c => stats.sectionalXp?.[c] || 0), 100); 
    
    return dbCategories.map((c, i) => {
      // Start at top (-90 degrees)
      const angle = i * angleStep - (Math.PI / 2);
      const val = (stats.sectionalXp?.[c] || 0) / maxXP;
      // Provide a small minimum radius so it doesn't entirely collapse to a dot
      const radius = 80 * Math.max(0.15, val); 
      return `${100 + radius * Math.cos(angle)},${100 + radius * Math.sin(angle)}`;
    }).join(" ");
  };

  const peerPoints = getPoints(data.peer);
  const mePoints = getPoints(data.me);

  return (
    <Card title="Subject Proficiency" subtitle="Skill distribution based on Sectional XP">
      <div className="relative flex flex-col items-center justify-center flex-1 py-6">
        <svg viewBox="0 0 200 200" className="w-full max-w-[280px] md:max-w-[320px] h-auto overflow-visible">
          {/* Concentric rings */}
          {[0.25, 0.5, 0.75, 1].map((scale) => (
            <circle key={scale} cx="100" cy="100" r={80 * scale} fill="none" stroke="#E5E7EB" strokeDasharray="4 4" />
          ))}
          
          {/* Axis lines and category labels */}
          {dbCategories.map((c, i) => {
            const angle = i * angleStep - (Math.PI / 2);
            const x2 = 100 + 80 * Math.cos(angle);
            const y2 = 100 + 80 * Math.sin(angle);
            
            // Push text slightly further out than the maximum radius
            const textRadius = 95;
            const tx = 100 + textRadius * Math.cos(angle);
            const ty = 100 + textRadius * Math.sin(angle);
            
            // Determine text anchor based on X position to prevent clipping
            let anchor = "middle";
            if (Math.abs(tx - 100) > 10) {
              anchor = tx > 100 ? "start" : "end";
            }

            return (
              <React.Fragment key={c}>
                <line x1="100" y1="100" x2={x2} y2={y2} stroke="#E5E7EB" />
                <text x={tx} y={ty + 4} textAnchor={anchor} className="text-[10px] fill-gray-500 font-bold">
                  {c}
                </text>
              </React.Fragment>
            );
          })}

          <polygon points={peerPoints} fill="rgb(var(--brand-540))" fillOpacity="0.1" stroke="rgb(var(--brand-540))" strokeWidth="2.5" />
          <polygon points={mePoints} fill="none" stroke="rgb(var(--brand-205))" strokeWidth="2.5" strokeDasharray="4 2" />
        </svg>

        <div className="flex gap-8 mt-12">
          <div className="flex items-center gap-3">
            <span className="w-4 h-4 rounded-full bg-brand-540" />
            <span className="text-sm font-bold text-gray-700">{data.peer.username}</span>
          </div>
          <div className="flex items-center gap-3">
            <span className="w-4 h-4 rounded-full border-2 border-brand-205" />
            <span className="text-sm font-bold text-gray-700">You</span>
          </div>
        </div>
      </div>
    </Card>
  );
};

// --- Daily Focus Intensity (Line) ---
const DailyFocusIntensity = ({ data }) => {
  if (!data) return null;

  const days = ['MON', 'TUE', 'WED', 'THU', 'FRI', 'SAT', 'SUN'];
  const weekDays = [...days, ...days];

  // Use heatmap data (all 14 days)
  const peerHeatmap = data.peer.heatmap || [1, 2, 2, 3, 1, 0, 4, 2, 3, 1, 1, 2, 4, 0];
  const meHeatmap = data.me.heatmap || [2, 1, 3, 2, 4, 2, 1, 3, 1, 2, 1, 0, 1, 3];

  const peerWeek = peerHeatmap.slice(0, 14);
  const meWeek = meHeatmap.slice(0, 14);

  // SVG Chart Dimensions
  const w = 400;
  const h = 160;

  // Map values to coordinates
  const mapPoints = (arr) => arr.map((val, i) => ({
    x: (i / 13) * w,
    y: h - (val / 4) * h
  }));

  // Generate smooth cubic bezier curve
  const getSmoothPath = (points) => {
    if (points.length === 0) return "";
    let path = `M ${points[0].x},${points[0].y}`;
    for (let i = 0; i < points.length - 1; i++) {
      const p1 = points[i];
      const p2 = points[i + 1];
      const cx = (p1.x + p2.x) / 2;
      path += ` C ${cx},${p1.y} ${cx},${p2.y} ${p2.x},${p2.y}`;
    }
    return path;
  };

  const peerPath = getSmoothPath(mapPoints(peerWeek));
  const mePath = getSmoothPath(mapPoints(meWeek));

  const peerAvg = Math.round((peerWeek.reduce((a, b) => a + b, 0) / (14 * 4)) * 100);
  const meAvg = Math.round((meWeek.reduce((a, b) => a + b, 0) / (14 * 4)) * 100);

  return (
    <Card title="Daily Focus Intensity" subtitle="Cognitive load tracking over the last 14 days" badge="14-DAY VIEW">
      <div className="flex-1 flex flex-col justify-between mt-6">
        
        {/* Chart Area */}
        <div className="relative w-full h-[220px]">
          {/* Axis decorations mimicking design L-shape */}
          <div className="absolute left-0 top-0 bottom-6 w-3 bg-[var(--border-subtle)] opacity-40 rounded-sm" />
          <div className="absolute left-3 right-0 top-0 h-3 bg-[var(--border-subtle)] opacity-40 rounded-sm" />
          
          <div className="absolute inset-0 pb-8 pl-4 pt-4 pr-2">
            <svg viewBox={`0 -10 ${w} ${h + 20}`} className="w-full h-full overflow-visible" preserveAspectRatio="none">
              <path d={mePath} fill="none" stroke="rgb(var(--brand-205))" strokeWidth="4" strokeDasharray="8 6" strokeLinecap="round" strokeLinejoin="round" />
              <path d={peerPath} fill="none" stroke="rgb(var(--brand-540))" strokeWidth="4" strokeLinecap="round" strokeLinejoin="round" />
            </svg>
          </div>

          {/* X Axis Labels */}
          <div className="absolute bottom-0 left-4 right-2 flex justify-between">
            {weekDays.map((day, i) => (
              <span key={i} className={`text-[10px] font-bold text-gray-400 uppercase tracking-widest ${i % 2 === 0 ? '' : 'invisible'}`}>{day}</span>
            ))}
          </div>
        </div>

        {/* Avg Intensity Boxes */}
        <div className="grid grid-cols-2 gap-6 mt-8">
          <div className="bg-[#f4f7f9] p-5 rounded-2xl border border-gray-50 flex flex-col justify-center">
            <span className="text-[11px] font-medium text-gray-500 mb-2">Avg. Daily Intensity</span>
            <div className="flex items-baseline gap-2">
              <span className="text-3xl font-bold text-brand-540">{peerAvg}%</span>
              <span className="text-xs font-semibold text-gray-500 truncate" title={data.peer.username}>{data.peer.username}</span>
            </div>
          </div>
          <div className="bg-[#f4f7f9] p-5 rounded-2xl border border-gray-50 flex flex-col justify-center">
            <span className="text-[11px] font-medium text-gray-500 mb-2">Avg. Daily Intensity</span>
            <div className="flex items-baseline gap-2">
              <span className="text-3xl font-bold text-brand-205">{meAvg}%</span>
              <span className="text-xs font-semibold text-gray-500 truncate" title="You">You</span>
            </div>
          </div>
        </div>
      </div>
    </Card>
  );
};

// --- Behavioral Insights ---
const BehavioralInsights = ({ data }) => {
  if (!data) return null;

  const getInsight = () => {
    const diffMinutes = (data.me.focusMinutes || 0) - (data.peer.focusMinutes || 0);
    const formatDuration = (mins) => {
      const m = Math.abs(mins);
      if (m === 0) return '0 minutes';
      const h = Math.floor(m / 60);
      const r = m % 60;
      return h > 0 ? (r > 0 ? `${h}h ${r}m` : `${h} hours`) : `${m} minutes`;
    };
    if (diffMinutes > 0) {
        return {
            title: "Focus Champion",
            description: `You have ${formatDuration(diffMinutes)} more focus time than ${data.peer.username}. Keep up the deep work!`,
            icon: <Timer className="w-8 h-8" />,
            variant: "primary"
        };
    } else if (diffMinutes < 0) {
        return {
            title: "Focus Gap",
            description: `${data.peer.username} has accumulated ${formatDuration(diffMinutes)} more focus time. Try scheduling more study sessions!`,
            icon: <Timer className="w-8 h-8" />,
            variant: "secondary"
        };
    }
    return {
        title: "Evenly Matched",
        description: `You and ${data.peer.username} have logged the same amount of focus time. Keep the competition alive!`,
        icon: <Timer className="w-8 h-8" />,
        variant: "secondary"
    };
  };

  const getNotesInsight = () => {
    if (data.me.totalNotes > data.peer.totalNotes) {
        return {
            title: "Diligent Note Taker",
            description: `You've created ${data.me.totalNotes} notes compared to their ${data.peer.totalNotes}. Your documentation is superior.`,
            icon: <FileText className="w-8 h-8" />,
            variant: "secondary"
        };
    } else {
        return {
            title: "Note Taking Gap",
            description: `${data.peer.username} relies heavily on notes (${data.peer.totalNotes}). Consider taking more notes during your sessions.`,
            icon: <FileText className="w-8 h-8" />,
            variant: "secondary"
        };
    }
  };

  const getPomodoroInsight = () => {
      const diff = Math.abs(data.me.totalPomodoros - data.peer.totalPomodoros);
      const more = data.me.totalPomodoros > data.peer.totalPomodoros;
      return {
          title: "Pomodoro Technique",
          description: `You've completed ${data.me.totalPomodoros} Pomodoro sessions, which is ${diff} ${more ? 'more' : 'fewer'} than ${data.peer.username}.`,
          icon: <BrainCircuit className="w-8 h-8" />,
          variant: "secondary"
      }
  };

  const insights = [
    { id: 1, ...getInsight() },
    { id: 2, ...getNotesInsight() },
    { id: 3, ...getPomodoroInsight() }
  ];

  return (
    <section className="mt-8 md:mt-10 print:mt-6 grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 print:grid-cols-3 gap-6 md:gap-8 print:gap-4">
      {insights.map((item) => (
        <div
          key={item.id}
          className={`p-6 md:p-10 print:p-6 rounded-3xl md:rounded-[40px] print:rounded-2xl border transition-all duration-300 hover:scale-[1.02] break-inside-avoid print:break-inside-avoid print:shadow-none ${
            item.variant === 'primary'
              ? "bg-brand-540 text-white border-brand-540 shadow-xl shadow-purple-100 print:[print-color-adjust:exact]"
              : "bg-white text-gray-900 border-gray-100 shadow-sm print:border-gray-200"
          }`}
        >
          <div className={`mb-6 md:mb-8 print:mb-4 ${item.variant === 'primary' ? "text-white" : "text-brand-540"}`}>
            {item.icon}
          </div>
          <h3 className="text-xl md:text-2xl print:text-lg font-bold tracking-tight mb-3 md:mb-4 print:mb-2">
            {item.title}
          </h3>
          <p className={`text-sm md:text-base print:text-xs leading-relaxed ${
            item.variant === 'primary' ? "text-purple-100" : "text-gray-500"
          }`}>
            {item.description}
          </p>
        </div>
      ))}
    </section>
  );
};

const ComparisonCTA = () => {
  const navigate = useNavigate();
  return (
    <section className="bg-white p-8 md:p-20 rounded-3xl md:rounded-[40px] border border-gray-100 shadow-sm mt-8 md:mt-10 flex flex-col items-center text-center print:hidden">
      <h2 className="text-3xl md:text-4xl font-bold text-gray-900 tracking-tight max-w-2xl">
        Ready to Close the Gap?
      </h2>
      
      <p className="text-gray-600 text-lg md:text-xl mt-6 mb-12 max-w-3xl leading-relaxed">
        Start a Focus Session to remove the gap, then in the Schedule Optimization tab, apply the suggested changes to align your study blocks with your natural circadian rhythm.
      </p>

      <div className="flex flex-col sm:flex-row gap-6">
        <button onClick={() => navigate('/schedule')} className="flex items-center gap-3 px-10 py-5 rounded-full text-white bg-brand-520 hover:bg-brand-540 transition-all hover:scale-105 shadow-xl shadow-purple-200 text-base font-bold">
          <Play className="w-6 h-6 fill-current" />
          Apply Schedule Optimization
        </button>
        <button onClick={() => window.print()} className="flex items-center gap-3 px-10 py-5 rounded-full text-gray-700 bg-gray-100 hover:bg-gray-200 transition-all text-base font-bold">
          <FileText className="w-6 h-6 text-gray-500" />
          Download PDF Report
        </button>
      </div>
    </section>
  );
};


// --- Full Page Layout ---
const PeerComparisonPage = () => {
  const [searchParams] = useSearchParams();
  const navigate = useNavigate();
  const [data, setData] = useState(null);
  const [dbCategories, setDbCategories] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  useEffect(() => {
    const fetchData = async () => {
      const userId = searchParams.get('userId');
      const peerId = searchParams.get('peerId');
      
      if (!userId || !peerId) {
        setError("Please select a peer from the Peer Comparison tab (above Your Standing) on the Leaderboard page to generate a report.");
        setLoading(false);
        return;
      }

      try {
        setLoading(true);
        // Fetch both comparison data and available categories concurrently
        const [resCompare, resCategories] = await Promise.all([
          api.get(`/leaderboards/compare/${userId}/${peerId}`),
          api.get('/leaderboards/sectional/categories')
        ]);
        
        setData(resCompare.data);
        const names = (resCategories.data || []).filter(Boolean);
        setDbCategories(names.length > 0 ? names : ["Computer Science", "Mathematics", "Physics"]); // Fallback just in case
        
      } catch (err) {
        console.error("Failed to fetch peer comparison data", err);
        setError("Failed to load peer comparison data.");
      } finally {
        setLoading(false);
      }
    };
    fetchData();
  }, [searchParams]);

  return (
    <div className="min-h-screen bg-[var(--bg-page)] text-[var(--text-primary)] flex flex-col font-inter print:min-h-0 print:bg-white print:block">
      <Navbar />
      
      <div className="flex flex-1 relative items-start print:block">
        <Sidebar />

        <main className="flex-1 min-w-0 p-4 lg:p-8 print:p-0 print:m-0 print:w-full print:max-w-none">
          <div className="max-w-[1400px] mx-auto print:max-w-none print:w-full">
            <button
              onClick={() => navigate('/leaderboard')}
              className="flex items-center gap-2 text-indigo-600 hover:text-indigo-800 font-bold mb-6 transition-colors group cursor-pointer text-sm print:hidden"
            >
              <ArrowLeft size={18} className="group-hover:-translate-x-1 transition-transform" />
              Back to Leaderboard
            </button>

            {loading && (
               <div className="flex items-center justify-center h-64 print:hidden">
                  <div className="animate-spin rounded-full h-12 w-12 border-b-2 border-brand-520"></div>
               </div>
            )}

            {error && !loading && (
               <div className="bg-red-50 text-red-600 p-6 rounded-2xl flex items-center gap-4">
                  <AlertCircle />
                  <p className="font-medium">{error}</p>
               </div>
            )}

            {!loading && !error && data && (
              <>
                {/* Header Section */}
                <PeerComparisonTitle data={data} />
                
                {/* Charts Grid */}
                <div className="grid grid-cols-1 lg:grid-cols-12 print:grid-cols-12 gap-6 md:gap-10 print:gap-6">
                  <div className="lg:col-span-5 print:col-span-5">
                    <SubjectProficiency data={data} dbCategories={dbCategories} />
                  </div>
                  <div className="lg:col-span-7 print:col-span-7">
                    <DailyFocusIntensity data={data} />
                  </div>
                </div>

                {/* Behavioral Insights Cards */}
                <BehavioralInsights data={data} />

                {/* Weekly Focus Heatmap Section */}
                <WeeklyFocusHeatmap data={data} />

                {/* CTA Section */}
                <ComparisonCTA />
              </>
            )}
          </div>
        </main>
      </div>
    </div>
  );
};

export default PeerComparisonPage;