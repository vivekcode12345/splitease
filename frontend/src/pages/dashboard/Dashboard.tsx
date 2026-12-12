import * as React from "react";
import { useNavigate } from "react-router-dom";
import { useAuth } from "../../context/AuthContext";
import { groupsApi } from "../../api/groups";
import type { GroupResponse } from "../../types";
import { Sidebar } from "../../components/layout/Sidebar";
import { OverviewTab } from "./OverviewTab";
import { ExpensesTab } from "./ExpensesTab";
import { SettleTab } from "./SettleTab";
import { SettlementsTab } from "./SettlementsTab";
import { CreateGroupModal } from "../../components/groups/CreateGroupModal";
import { JoinGroupModal } from "../../components/groups/JoinGroupModal";
import { Button } from "../../components/ui/Button";
import { Copy, Menu, Plus } from "lucide-react";
import { Toast } from "../../components/ui/Toast";

type Tab = "overview" | "expenses" | "settle" | "settlements";

const Dashboard: React.FC = () => {
  const navigate = useNavigate();
  const { logout, user } = useAuth();
  const [groups, setGroups] = React.useState<GroupResponse[]>([]);
  const [activeGroup, setActiveGroup] = React.useState<GroupResponse | null>(
    null,
  );
  const [activeTab, setActiveTab] = React.useState<Tab>("overview");
  const [createGroupOpen, setCreateGroupOpen] = React.useState(false);
  const [joinGroupOpen, setJoinGroupOpen] = React.useState(false);
  const [isSidebarOpen, setIsSidebarOpen] = React.useState(() =>
    typeof window !== "undefined" &&
    window.matchMedia("(min-width: 768px)").matches,
  );
  const [toast, setToast] = React.useState<{
    message: string;
    type: "error" | "success";
  } | null>(null);
  const [loading, setLoading] = React.useState(false);

  React.useEffect(() => {
    const desktopQuery = window.matchMedia("(min-width: 768px)");
    const syncSidebarWithViewport = (event: MediaQueryListEvent) => {
      setIsSidebarOpen(event.matches);
    };

    desktopQuery.addEventListener("change", syncSidebarWithViewport);
    return () =>
      desktopQuery.removeEventListener("change", syncSidebarWithViewport);
  }, []);

  const loadGroups = async () => {
    setLoading(true);
    try {
      const data = await groupsApi.list();
      setGroups(data);
      if (data.length > 0 && !activeGroup) {
        setActiveGroup(data[0]);
      }
    } catch (err: any) {
      setToast({
        message: err.message || "Failed to load groups",
        type: "error",
      });
    } finally {
      setLoading(false);
    }
  };

  React.useEffect(() => {
    loadGroups();
  }, []);

  const handleCreateGroup = async (data: {
    name: string;
    description?: string;
  }) => {
    try {
      const newGroup = await groupsApi.create(data);
      setGroups((prev) => [...prev, newGroup]);
      setActiveGroup(newGroup);
      setCreateGroupOpen(false);
      setToast({ message: "Group created successfully!", type: "success" });
    } catch (err: any) {
      setToast({
        message: err.message || "Failed to create group",
        type: "error",
      });
    }
  };

  const handleJoinGroup = async (data: { inviteCode: string }) => {
    try {
      const joinedGroup = await groupsApi.join(data);
      setGroups((prev) => [...prev, joinedGroup]);
      setActiveGroup(joinedGroup);
      setJoinGroupOpen(false);
      setToast({ message: "Joined group successfully!", type: "success" });
    } catch (err: any) {
      setToast({
        message: err.message || "Failed to join group",
        type: "error",
      });
    }
  };

  const copyInviteCode = async (code: string) => {
    await navigator.clipboard.writeText(code);
    setToast({ message: "Invite code copied to clipboard!", type: "success" });
  };

  if (loading || !user) return null;

  return (
    <div className="flex h-screen bg-slate-50">
      {isSidebarOpen && (
        <button
          type="button"
          aria-label="Close sidebar"
          onClick={() => setIsSidebarOpen(false)}
          className="fixed inset-0 z-30 bg-slate-900/30 md:hidden"
        />
      )}
      <Sidebar
        groups={groups.map((g) => ({
          id: g.id,
          name: g.name,
          memberCount: g.memberCount,
          userRole: g.userRole,
          inviteCode: g.inviteCode,
        }))}
        activeGroupId={activeGroup?.id || null}
        onSelectGroup={(id) => {
          const group = groups.find((g) => g.id === id);
          setActiveGroup(group || null);
          setActiveTab("overview");
        }}
        onCreateGroup={() => setCreateGroupOpen(true)}
        onJoinGroup={() => setJoinGroupOpen(true)}
        onLogout={() => logout()}
        isOpen={isSidebarOpen}
        onClose={() => setIsSidebarOpen(false)}
      />

      <div
        className={`relative z-20 flex flex-1 flex-col overflow-hidden transition-[margin] duration-300 ease-in-out ${
          isSidebarOpen ? "md:ml-64" : "md:ml-0"
        }`}
      >
        <header className="h-16 border-b border-slate-200 bg-white px-6 flex items-center justify-between z-20">
          <div className="flex items-center gap-4">
            <button
              type="button"
              onClick={() => setIsSidebarOpen((open) => !open)}
              aria-controls="dashboard-sidebar"
              aria-label={isSidebarOpen ? "Collapse sidebar" : "Expand sidebar"}
              aria-expanded={isSidebarOpen}
              title={isSidebarOpen ? "Collapse sidebar" : "Expand sidebar"}
              className="flex h-9 w-9 items-center justify-center rounded-md text-slate-500 transition-colors hover:bg-slate-100 hover:text-slate-900"
            >
              <Menu size={20} />
            </button>
            <button
              onClick={() => navigate("/login")}
              className="text-slate-500 hover:text-slate-700"
            >
              ← Back
            </button>
            <h1 className="text-lg font-bold text-slate-900">
              {activeGroup?.name || "Select a group"}
            </h1>
            {activeGroup && (
              <div className="flex items-center gap-2 ml-4">
                <span className="text-xs font-medium text-slate-500 uppercase tracking-wider">
                  {activeGroup.userRole}
                </span>
                <Button
                  variant="outline"
                  size="sm"
                  onClick={() => copyInviteCode(activeGroup.inviteCode)}
                >
                  <Copy size={14} /> {activeGroup.inviteCode}
                </Button>
              </div>
            )}
          </div>
          <div className="flex items-center gap-2">
            <Button
              variant="outline"
              size="sm"
              onClick={() => setActiveTab("overview")}
            >
              Overview
            </Button>
            <Button
              variant="outline"
              size="sm"
              onClick={() => setActiveTab("expenses")}
            >
              Expenses
            </Button>
            <Button
              variant="outline"
              size="sm"
              onClick={() => setActiveTab("settle")}
            >
              Smart Settle
            </Button>
            <Button
              variant="outline"
              size="sm"
              onClick={() => setActiveTab("settlements")}
            >
              Settlements
            </Button>
          </div>
        </header>

        <main className="flex-1 overflow-y-auto p-6 bg-slate-50">
          {toast && (
            <Toast
              message={toast.message}
              type={toast.type}
              onClose={() => setToast(null)}
            />
          )}
          {!activeGroup ? (
            <div className="flex h-full min-h-64 flex-col items-center justify-center gap-4 text-slate-500">
              <p className="text-sm">Select a group to get started</p>
              <Button
                variant="emerald"
                onClick={() => setCreateGroupOpen(true)}
              >
                <Plus size={16} /> Create Group
              </Button>
            </div>
          ) : (
            <>
              {activeTab === "overview" && (
                <OverviewTab groupId={activeGroup.id} />
              )}
              {activeTab === "expenses" && (
                <ExpensesTab groupId={activeGroup.id} />
              )}
              {activeTab === "settle" && <SettleTab groupId={activeGroup.id} />}
              {activeTab === "settlements" && (
                <SettlementsTab groupId={activeGroup.id} />
              )}
            </>
          )}
        </main>
      </div>

      <CreateGroupModal
        isOpen={createGroupOpen}
        onClose={() => setCreateGroupOpen(false)}
        onSuccess={handleCreateGroup}
      />
      <JoinGroupModal
        isOpen={joinGroupOpen}
        onClose={() => setJoinGroupOpen(false)}
        onSuccess={handleJoinGroup}
      />
    </div>
  );
};

export default Dashboard;
