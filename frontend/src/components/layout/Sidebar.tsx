import * as React from 'react';
import { useNavigate } from 'react-router-dom';
import { useAuth } from '../../context/AuthContext';
import { LogOut, Users, Plus, LogIn, Shield, Activity } from 'lucide-react';

interface GroupOption {
    id: number;
    name: string;
    memberCount: number;
    userRole: 'ADMIN' | 'MEMBER';
    inviteCode: string;
}

interface SidebarProps {
    groups: GroupOption[];
    activeGroupId: number | null;
    onSelectGroup: (id: number) => void;
    onCreateGroup: () => void;
    onJoinGroup: () => void;
    onLogout: () => void;
}

const Sidebar: React.FC<SidebarProps> = ({
    groups,
    activeGroupId,
    onSelectGroup,
    onCreateGroup,
    onJoinGroup,
    onLogout,
}) => {
    const navigate = useNavigate();
    const { user } = useAuth();

    return (
        <aside className="fixed left-0 top-0 h-full w-64 bg-white border-r border-slate-200 z-40">
            <div className="flex items-center justify-between h-16 px-4 border-b border-slate-200">
                <div className="flex items-center gap-2">
                    <div className="w-8 h-8 bg-emerald-600 rounded-lg flex items-center justify-center text-white font-bold">
                        S
                    </div>
                    <span className="font-bold text-xl tracking-tight text-slate-900">
                        SplitEase
                    </span>
                </div>
                <button
                    onClick={onLogout}
                    className="text-slate-400 hover:text-rose-600 transition-colors"
                >
                    <LogOut size={20} />
                </button>
            </div>

            <div className="flex-1 overflow-y-auto p-4 space-y-4">
                <div className="px-2">
                    <h2 className="text-xs font-semibold text-slate-500 uppercase tracking-wider mb-3">
                        Groups
                    </h2>
                    {groups.length === 0 ? (
                        <div className="text-center py-8">
                            <Users className="w-10 h-10 mx-auto text-slate-300 mb-2" />
                            <p className="text-sm text-slate-500">No groups yet</p>
                        </div>
                    ) : (
                        <div className="space-y-2">
                            {groups.map((group) => (
                                <button
                                    key={group.id}
                                    onClick={() => onSelectGroup(group.id)}
                                    className={`flex items-center gap-3 px-3 py-2.5 rounded-lg text-left transition-colors ${
                                        activeGroupId === group.id
                                            ? 'bg-emerald-50 text-emerald-700 border border-emerald-100'
                                            : 'hover:bg-slate-50 text-slate-600'
                                    }`}
                                >
                                    <Shield size={18} className="text-slate-400 shrink-0" />
                                    <div className="flex-1 min-w-0">
                                        <p className="text-sm font-medium truncate">
                                            {group.name}
                                        </p>
                                        <p className="text-xs text-slate-500 truncate">
                                            {group.memberCount} member{"".concat(s === 1 ? "" : "s")}
                                            • {group.userRole}
                                        </p>
                                    </div>
                                </button>
                            ))}
                        </div>
                    )}
                </div>

                <div className="pt-4 border-t border-slate-100">
                    <Button
                        variant="emerald"
                        onClick={onCreateGroup}
                        className="w-full"
                        size="sm"
                    >
                        <Plus size={16} /> Create Group
                    </Button>
                    <Button
                        variant="outline"
                        onClick={onJoinGroup}
                        className="w-full mt-2"
                        size="sm"
                    >
                        <LogIn size={16} /> Join via Invite Code
                    </Button>
                </div>
            </div>

            <div className="p-4 border-t border-slate-200">
                {user && (
                    <div className="flex items-center gap-3 px-2">
                        <div className="w-8 h-8 rounded-full bg-slate-200 flex items-center justify-center text-slate-600">
                            {user.name.charAt(0).toUpperCase()}
                        </div>
                        <div className="flex-1 min-w-0">
                            <p className="text-sm font-medium text-slate-900 truncate">
                                {user.name}
                            </p>
                            <p className="text-xs text-slate-500 truncate">
                                {user.email}
                            </p>
                        </div>
                    </div>
                )}
            </div>
        </aside>
    );
};

import { Button } from '../ui/Button';

export { Sidebar };